package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocTemplateFieldConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocGridAttr;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocGridAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.configengine.service.DocContentService;
import com.fis.file.document.model.DocxFillData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * {@code JOIN:<dấu nối>}: gom mọi dòng lưới vào một placeholder đầu văn bản — dòng "+ Chỉ tiêu an toàn thực phẩm" của
 * PKTCL liệt kê HỒ SƠ KÈM THEO "<Loại> số: <Số> ngày <Ngày cấp> của <Đơn vị cấp>" nối bằng "; " (md LUONG_THUC/02
 * dòng 144, Jira DTNN_2026_PM-709).
 */
@ExtendWith(MockitoExtension.class)
class DocTemplateRenderServiceJoinTest {

    private static final long DOC_ID = 31L;
    private static final String GRID = "DOSSIER_DOC";
    private static final String ROW_PATTERN = "${HS_LOAI} số: ${HS_SO} ngày ${HS_NGAY} của ${HS_DONVI}";

    @Mock private DocHeaderRepository docHeaderRepository;
    @Mock private DocAttrRepository docAttrRepository;
    @Mock private DocGridAttrRepository docGridAttrRepository;
    @Mock private DocSignatureRepository docSignatureRepository;
    @Mock private DocOptionLabelResolver optionLabelResolver;
    @Mock private DocOptionLabelResolver.Session labels;
    @Mock private DocContentService docContentService;

    @InjectMocks private DocTemplateRenderServiceImpl service;

    private final List<DocGridAttr> gridAttrs = new ArrayList<>();

    @BeforeEach
    void setUp() {
        when(docHeaderRepository.findActiveById(DOC_ID)).thenReturn(Optional.of(DocHeader.builder().docHeaderId(DOC_ID).build()));
        when(docAttrRepository.findByDocHeaderId(DOC_ID)).thenReturn(List.of());
        when(docGridAttrRepository.findByDocHeaderIdOrderByGridKeyAscRowNoAsc(DOC_ID)).thenReturn(gridAttrs);
        when(docSignatureRepository.findByOwnerTableAndOwnerIdOrderBySignOrderAscIdAsc(any(), eq(DOC_ID))).thenReturn(List.of());
        lenient().when(optionLabelResolver.open("PKTCL")).thenReturn(labels);
        lenient().when(labels.label(eq("ATTACH_DOC_TYPE"), eq(GRID), eq("CTGD"), any())).thenReturn("Chứng thư giám định");
        lenient().when(labels.label(eq("ATTACH_DOC_TYPE"), eq(GRID), eq("PKN"), any())).thenReturn("Phiếu kết quả thử nghiệm");
    }

    private void row(int rowNo, String type, String no, String issueDate, String issuer) {
        cell(rowNo, "ATTACH_DOC_TYPE", type);
        cell(rowNo, "ATTACH_DOC_NO", no);
        cell(rowNo, "ATTACH_DOC_ISSUE_DATE", issueDate);
        cell(rowNo, "ATTACH_DOC_ISSUER", issuer);
    }

    private void cell(int rowNo, String fieldKey, String value) {
        gridAttrs.add(DocGridAttr.builder().gridKey(GRID).rowNo(rowNo).fieldKey(fieldKey).value(value).build());
    }

    static DocTemplateFieldConfigDto field(String placeholder, String fieldKey, String transform, String defaultText) {
        DocTemplateFieldConfigDto f = new DocTemplateFieldConfigDto();
        f.setPlaceholder(placeholder);
        f.setSourceKind("GRID_ATTR");
        f.setFieldKey(fieldKey);
        f.setGridKey(GRID);
        f.setTransform(transform);
        f.setDefaultText(defaultText);
        return f;
    }

    /** 4 ô dùng trong mẫu dòng (không đặt trong bảng nào của .docx) + 1 ô JOIN theo mẫu. */
    static List<DocTemplateFieldConfigDto> patternFields(String joinTransform) {
        return List.of(
                field("${HS_LOAI}", "ATTACH_DOC_TYPE", "OPTION_LABEL", null),
                field("${HS_SO}", "ATTACH_DOC_NO", null, null),
                field("${HS_NGAY}", "ATTACH_DOC_ISSUE_DATE", null, null),
                field("${HS_DONVI}", "ATTACH_DOC_ISSUER", null, null),
                field("${ATTP_HO_SO}", null, joinTransform, ROW_PATTERN));
    }

    private DocxFillData build(List<DocTemplateFieldConfigDto> fields) {
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setCode("PKTCL");
        config.setTemplateFields(fields);
        return service.buildFillData(DOC_ID, config);
    }

    @Test
    void ghepTheoMauDong_noiBangDauChamPhay_boDongTrong() {
        row(1, "CTGD", "CT-01/2026", "2026-10-13", "Vinacontrol");
        cell(2, "ATTACH_NOTE", "dòng chưa chọn chứng từ");
        row(3, "PKN", "KQ-07", "2026-10-20", "Quatest 1");

        DocxFillData data = build(patternFields("JOIN:; "));

        assertThat(data.getPlaceholders()).containsEntry("${ATTP_HO_SO}",
                "Chứng thư giám định số: CT-01/2026 ngày 13/10/2026 của Vinacontrol; "
                        + "Phiếu kết quả thử nghiệm số: KQ-07 ngày 20/10/2026 của Quatest 1");
    }

    @Test
    void oJoin_khongNhanDong_vaKhongKhaiVaoLuoi() {
        row(1, "CTGD", "CT-01/2026", "2026-10-13", "Vinacontrol");

        DocxFillData data = build(patternFields("JOIN:; "));

        assertThat(data.getGridPlaceholders().get(GRID)).doesNotContain("${ATTP_HO_SO}").contains("${HS_SO}");
        assertThat(data.getRows()).allSatisfy(r -> assertThat(r).doesNotContainKey("${ATTP_HO_SO}"));
    }

    @Test
    void joinTran_dungDauNoiMacDinh() {
        row(1, "CTGD", "A", "2026-10-13", "X");
        row(2, "PKN", "B", "2026-10-14", "Y");

        DocxFillData data = build(patternFields("JOIN"));

        assertThat(data.getPlaceholders().get("${ATTP_HO_SO}")).contains("; Phiếu kết quả thử nghiệm số: B");
    }

    @Test
    void ghepMotCot_boOTrong_apBienDoiTungO() {
        cell(1, "ATTACH_DOC_NO", "ct-01");
        cell(2, "ATTACH_DOC_NO", " ");
        cell(3, "ATTACH_DOC_NO", "kq-07");

        DocxFillData data = build(List.of(field("${SO_HO_SO}", "ATTACH_DOC_NO", "UPPER+JOIN:, ", "……")));

        assertThat(data.getPlaceholders()).containsEntry("${SO_HO_SO}", "CT-01, KQ-07");
        // Lưới chỉ có ô JOIN: không khai lưới, bảng nào trong mẫu cũng không bị coi là bảng lặp của nó
        assertThat(data.getGridPlaceholders()).doesNotContainKey(GRID);
    }

    @Test
    void ghepMotCot_ngayIso_vanTuDoiDdMmYyyy() {
        cell(1, "ATTACH_DOC_ISSUE_DATE", "2026-10-13");
        cell(2, "ATTACH_DOC_ISSUE_DATE", "2026-10-20");

        DocxFillData data = build(List.of(field("${NGAY_CAP}", "ATTACH_DOC_ISSUE_DATE", "JOIN: - ", null)));

        assertThat(data.getPlaceholders()).containsEntry("${NGAY_CAP}", "13/10/2026 - 20/10/2026");
    }

    @Test
    void placeholderKhaiKhongCoVo_vanKhop_vaKhongDungTienTo() {
        row(1, "CTGD", "CT-01", "2026-10-13", "Vinacontrol");
        cell(1, "ATTACH_NOTE", "ghi chú");

        DocxFillData data = build(List.of(
                field("HS_SO", "ATTACH_DOC_NO", null, null),
                field("HS_SO_GHI_CHU", "ATTACH_NOTE", null, null),
                field("${ATTP_HO_SO}", null, "JOIN:; ", "số ${HS_SO} (${HS_SO_GHI_CHU}) ${KHONG_CO}")));

        assertThat(data.getPlaceholders()).containsEntry("${ATTP_HO_SO}", "số CT-01 (ghi chú) ${KHONG_CO}");
    }

    @Test
    void luoiRong_ghepMotCot_inDefaultText_ghepTheoMau_deTrong() {
        DocxFillData data = build(List.of(
                field("${SO_HO_SO}", "ATTACH_DOC_NO", "JOIN:; ", "……"),
                field("${ATTP_HO_SO}", null, "JOIN:; ", ROW_PATTERN)));

        assertThat(data.getPlaceholders()).containsEntry("${SO_HO_SO}", "……").containsEntry("${ATTP_HO_SO}", "");
    }
}
