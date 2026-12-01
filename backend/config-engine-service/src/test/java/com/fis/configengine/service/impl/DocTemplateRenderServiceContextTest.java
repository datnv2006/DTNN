package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static com.fis.configengine.service.impl.DocxTemplateBlocksTest.block;
import static com.fis.configengine.service.impl.DocxTemplateBlocksTest.docx;
import static com.fis.configengine.service.impl.DocxTemplateBlocksTest.part;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ngữ cảnh khối điều kiện {@code if:} của mẫu in Biên bản lấy mẫu: Loại kiểm tra lưu ở cột DOC_HEADER (không còn bản sao trong
 * DOC_ATTR của chứng từ đã lưu) nên phải được đưa vào ngữ cảnh, nếu không khối "Trước khi nhập kho" bị chọn nhầm cho mọi loại
 * khác. Chỉ áp cho BBLM — chứng từ khác giữ nguyên ngữ cảnh cũ.
 */
class DocTemplateRenderServiceContextTest {

    private static DocHeader header(String docTypeCode, String inspectionKind) {
        DocHeader header = new DocHeader();
        header.setDocTypeCode(docTypeCode);
        header.setDirection("IMPORT");
        header.setMethod("NHAP_DTHAU");
        header.setInspectionKind(inspectionKind);
        return header;
    }

    /** Cấu hình đã seed: ACTION_POLICY.headerKindInTemplate chỉ khai ở BBLM (việc khớp mã loại chứng từ nằm ở DocTypePolicyServiceImpl). */
    private static Map<String, String> ctx(DocHeader header, Map<String, String> attrs) {
        return DocTemplateRenderServiceImpl.templateContext(header, attrs, "BBLM".equals(header.getDocTypeCode()));
    }

    private static DocHeader bblm(String inspectionKind) {
        return header("BBLM", inspectionKind);
    }

    /** Mẫu kiểu BBLM: một khối cho Trước khi nhập kho (loại 0 hoặc trống) và một khối cho các loại còn lại. */
    private static byte[] template() throws Exception {
        return docx(block("INSPECTION_KIND IN ('', '0')", "KhoiTruocNhapKho")
                + block("INSPECTION_KIND NOT IN ('', '0')", "KhoiCacLoaiKhac"));
    }

    private static String printed(Map<String, String> context) throws Exception {
        return part(DocxTemplateBlocks.select(template(), context), "word/document.xml");
    }

    @Test
    void inspectionKindComesFromTheHeaderColumnWhenAttrsHaveNoCopy() {
        Map<String, String> context = ctx(bblm("1"), Map.of("GOODS_NAME", "Gạo"));

        assertThat(context).containsEntry("INSPECTION_KIND", "1")
                .containsEntry("DIRECTION", "IMPORT").containsEntry("METHOD", "NHAP_DTHAU")
                .containsEntry("GOODS_NAME", "Gạo");
    }

    @Test
    void headerColumnWinsOverAStaleCopyInAttrs() {
        Map<String, String> context = ctx(bblm(" 2 "), Map.of("INSPECTION_KIND", "0"));

        assertThat(context).containsEntry("INSPECTION_KIND", "2");
    }

    @Test
    void blankHeaderKindKeepsTheAttrCopyAndAddsNothingWhenThereIsNone() {
        assertThat(ctx(bblm(null), Map.of("INSPECTION_KIND", "3")))
                .containsEntry("INSPECTION_KIND", "3");
        assertThat(ctx(bblm("  "), Map.of("INSPECTION_KIND", "3")))
                .containsEntry("INSPECTION_KIND", "3");
        assertThat(ctx(bblm(null), Map.of()))
                .doesNotContainKey("INSPECTION_KIND");
    }

    @Test
    void savedBblmOfAnotherKindPrintsTheOtherKindsBlock() throws Exception {
        String xml = printed(ctx(bblm("1"), Map.of()));

        assertThat(xml).contains("KhoiCacLoaiKhac").doesNotContain("KhoiTruocNhapKho");
    }

    @Test
    void savedBeforeImportBblmPrintsTheBeforeImportBlock() throws Exception {
        String xml = printed(ctx(bblm("0"), Map.of()));

        assertThat(xml).contains("KhoiTruocNhapKho").doesNotContain("KhoiCacLoaiKhac");
    }

    /** Chứng từ khác BBLM giữ nguyên ngữ cảnh cũ: không thêm INSPECTION_KIND từ cột đầu chứng từ, bản sao trong DOC_ATTR vẫn dùng. */
    @Test
    void otherDocumentTypesKeepTheirOldContext() throws Exception {
        for (String other : new String[]{"BBBGM", "PKTCL", "BBLM_VT", "PNK", null}) {
            assertThat(ctx(header(other, "1"), Map.of()))
                    .as("loại chứng từ %s", other)
                    .doesNotContainKey("INSPECTION_KIND")
                    .containsEntry("DIRECTION", "IMPORT").containsEntry("METHOD", "NHAP_DTHAU");
            assertThat(ctx(header(other, "1"), Map.of("INSPECTION_KIND", "0")))
                    .containsEntry("INSPECTION_KIND", "0");
        }
        // Cùng kết quả in như trước khi sửa: không có khoá thì khối loại 0 được chọn
        String xml = printed(ctx(header("BBBGM", "1"), Map.of()));
        assertThat(xml).contains("KhoiTruocNhapKho").doesNotContain("KhoiCacLoaiKhac");
    }

    /** Đối chứng: ngữ cảnh cũ (chỉ DOC_ATTR + DIRECTION + METHOD) coi loại kiểm tra là rỗng nên chọn nhầm khối loại 0. */
    @Test
    void controlTheOldContextWithoutTheKeyPicksTheWrongBlock() throws Exception {
        Map<String, String> oldContext = new HashMap<>();
        oldContext.put("DIRECTION", "IMPORT");
        oldContext.put("METHOD", "NHAP_DTHAU");

        assertThat(printed(oldContext)).contains("KhoiTruocNhapKho");
    }
}
