package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocumentManagementDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.mapper.DocumentManagementMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Dòng danh sách văn bản: hai loại chứng từ đặt cùng một thông tin ở hai khoá khác nhau. */
class DocumentManagementMapperTest {

    private final DocumentManagementMapper mapper = new DocumentManagementMapper();

    private static DocHeader header(String docType, String direction, String status) {
        DocHeader h = new DocHeader();
        h.setDocHeaderId(9L);
        h.setDocTypeCode(docType);
        h.setDirection(direction);
        h.setDocNo("NOI-BO-1");
        h.setMethod("NHAP_DTHAU");
        h.setAbstractText("Trích yếu văn bản");
        h.setApprovalStatus(status);
        return h;
    }

    @Test
    @DisplayName("QDNH: số văn bản là DOC_NO, căn cứ lấy DECISION_NO · PARENT_DECISION_LEVEL · DECISION_SIGN_DATE, có Loại văn bản")
    void importDecision() {
        Map<String, String> attrs = Map.of(
                "GOODS_CATEGORY_CODE", "LT",
                "DECISION_KIND", "Quyết định nhập kho",
                "ISSUER_LEVEL", "Cấp Chi Cục",
                "DOC_DATE", "2026-10-01",
                "ISSUING_ORG_NAME", "Chi cục Hà Nội",
                "DECISION_NO", "112/QĐ-DTNN",
                "PARENT_DECISION_LEVEL", "Cấp Cục",
                "DECISION_SIGN_DATE", "2026-09-20");
        DocumentManagementDto d = mapper.toDto(header("QDNH", "IMPORT", "DaDuyet"), attrs, null, null);

        assertThat(d.getId()).isEqualTo(9L);
        assertThat(d.getDocTypeCode()).isEqualTo("QDNH");
        assertThat(d.getNhapXuat()).isEqualTo("nhap");
        assertThat(d.getLoaiHang()).isEqualTo("LT");
        assertThat(d.getHinhThuc()).isEqualTo("NHAP_DTHAU");
        assertThat(d.getLoaiQd()).isEqualTo("Quyết định nhập kho");
        assertThat(d.getDocumentNo()).isEqualTo("NOI-BO-1");
        assertThat(d.getCapThucHien()).isEqualTo("Cấp Chi Cục");
        assertThat(d.getNgayBanHanh()).isEqualTo("2026-10-01");
        assertThat(d.getDonViBanHanh()).isEqualTo("Chi cục Hà Nội");
        assertThat(d.getTrichYeu()).isEqualTo("Trích yếu văn bản");
        assertThat(d.getSoVbCanCu()).isEqualTo("112/QĐ-DTNN");
        assertThat(d.getCapVbCanCu()).isEqualTo("Cấp Cục");
        assertThat(d.getNgayVbCanCu()).isEqualTo("2026-09-20");
        assertThat(d.getTrangThai()).isEqualTo("DaDuyet");
        assertThat(d.getSource()).isEqualTo("soan-thao");
    }

    @Test
    @DisplayName("QDNH chưa ban hành (Dự thảo/Chờ duyệt/Từ chối/Hủy): chưa có số văn bản, Chưa thực hiện kể cả bản thay thế ở nhánh đang chạy")
    void importDecisionNotIssuedYet() {
        for (String status : new String[] {"DuThao", "ChoDuyet", "TuChoi", "DaHuy"}) {
            DocumentManagementDto d = mapper.toDto(header("QDNH", "IMPORT", status), Map.of(), null, "DangThucHien");
            assertThat(d.getDocumentNo()).as(status).isNull();
            assertThat(d.getTrangThaiThucHien()).as(status).isEqualTo("ChuaThucHien");
        }
        DocumentManagementDto expired = mapper.toDto(header("QDNH", "IMPORT", "HetHieuLuc"), Map.of(), null, "HoanThanh");
        assertThat(expired.getDocumentNo()).isEqualTo("NOI-BO-1");
        assertThat(expired.getTrangThaiThucHien()).isEqualTo("HoanThanh");
    }

    @Test
    @DisplayName("Phân loại lấy attr PHAN_LOAI; bản ghi cũ chưa có thì là Quyết định (QD)")
    void phanLoai() {
        assertThat(mapper.toDto(header("QDNH", "IMPORT", "DaDuyet"), Map.of("PHAN_LOAI", "CV"), null, null)
                .getPhanLoai()).isEqualTo("CV");
        assertThat(mapper.toDto(header("QDNH", "IMPORT", "DaDuyet"), Map.of(), null, null).getPhanLoai()).isEqualTo("QD");
        assertThat(mapper.toDto(header("QDXH", "EXPORT", "DaDuyet"), Map.of("PHAN_LOAI", " "), null, null)
                .getPhanLoai()).isEqualTo("QD");
    }

    @Test
    @DisplayName("Tờ trình (chứng từ nhập khác QDNH) Dự thảo: chưa có số văn bản, Chưa thực hiện — như QDNH")
    void proposalNotIssuedYet() {
        DocumentManagementDto d = mapper.toDto(header("TTNH", "IMPORT", "DuThao"),
                Map.of("PHAN_LOAI", "TTR", "DECISION_KIND", "Tờ trình nhập hàng"), null, null);
        assertThat(d.getDocumentNo()).isNull();
        assertThat(d.getTrangThaiThucHien()).isEqualTo("ChuaThucHien");
        assertThat(d.getLoaiQd()).isEqualTo("Tờ trình nhập hàng");
        assertThat(d.getNhapXuat()).isEqualTo("nhap");
    }

    @Test
    @DisplayName("QDXH Dự thảo vẫn giữ số và trạng thái thực hiện như cũ (chỉ QDNH lấy số khi duyệt)")
    void exportDecisionDraftUnchanged() {
        DocumentManagementDto d = mapper.toDto(header("QDXH", "EXPORT", "DuThao"),
                Map.of("DECISION_NO", "38/QĐ-CDTNNKV-II"), null, "DangThucHien");
        assertThat(d.getDocumentNo()).isEqualTo("38/QĐ-CDTNNKV-II");
        assertThat(d.getTrangThaiThucHien()).isEqualTo("DangThucHien");
    }

    @Test
    @DisplayName("QDXH: số văn bản là attr DECISION_NO (DOC_NO là số nội bộ), căn cứ lấy PARENT_*, không có Loại văn bản")
    void exportDecision() {
        Map<String, String> attrs = Map.of(
                "DECISION_KIND", "không dùng ở xuất",
                "DECISION_NO", "38/QĐ-CDTNNKV-II",
                "ISSUER_LEVEL", "4",
                "PARENT_DECISION_NO", "156/QĐ-DTNN",
                "PARENT_ISSUER_LEVEL", "3",
                "PARENT_DECISION_DATE", "2026-08-15");
        DocumentManagementDto d = mapper.toDto(header("QDXH", "EXPORT", "DaDuyet"), attrs, null, null);

        assertThat(d.getNhapXuat()).isEqualTo("xuat");
        assertThat(d.getDocumentNo()).isEqualTo("38/QĐ-CDTNNKV-II");
        assertThat(d.getLoaiQd()).isNull();
        assertThat(d.getCapThucHien()).isEqualTo("Cấp Chi Cục");
        assertThat(d.getSoVbCanCu()).isEqualTo("156/QĐ-DTNN");
        assertThat(d.getCapVbCanCu()).isEqualTo("Cấp Cục");
        assertThat(d.getNgayVbCanCu()).isEqualTo("2026-08-15");
        assertThat(d.getTrangThai()).isEqualTo("DaDuyet");
    }

    @Test
    @DisplayName("cấp ban hành chuẩn hóa về nhãn: mã số, mã chữ, nhãn có sẵn; giá trị lạ giữ nguyên; trống là null")
    void levelLabels() {
        DocHeader h = header("QDNH", "IMPORT", "DuThao");
        assertThat(level(h, "1")).isEqualTo("Cấp Nhà Nước");
        assertThat(level(h, "BO")).isEqualTo("Cấp Bộ");
        assertThat(level(h, "chi_cuc")).isEqualTo("Cấp Chi Cục");
        assertThat(level(h, "Cấp Cục")).isEqualTo("Cấp Cục");
        assertThat(level(h, "Thủ tướng")).isEqualTo("Thủ tướng");
        assertThat(level(h, "  ")).isNull();
        assertThat(mapper.toDto(h, null, null, null).getCapThucHien()).isNull();
    }

    private String level(DocHeader h, String raw) {
        return mapper.toDto(h, Map.of("ISSUER_LEVEL", raw), null, null).getCapThucHien();
    }

    @Test
    @DisplayName("trạng thái thực hiện: loại không theo dõi (null) coi như Chưa thực hiện; có giá trị thì giữ")
    void executionStatus() {
        DocHeader h = header("QDNH", "IMPORT", "DaDuyet");
        assertThat(mapper.toDto(h, Map.of(), null, null).getTrangThaiThucHien()).isEqualTo("ChuaThucHien");
        assertThat(mapper.toDto(h, Map.of(), null, "DangThucHien").getTrangThaiThucHien()).isEqualTo("DangThucHien");
    }

    @Test
    @DisplayName("lý do: Từ chối lấy lý do QLVB, Hủy lấy CANCEL_REASON, trạng thái khác để trống; ngày duyệt lấy EXT_APPROVAL_DATE")
    void reasonAndApprovalDate() {
        DocHeader rejected = header("QDNH", "IMPORT", "TuChoi");
        assertThat(mapper.toDto(rejected, Map.of(), "Thiếu căn cứ", null).getLyDo()).isEqualTo("Thiếu căn cứ");
        assertThat(mapper.toDto(rejected, Map.of(), null, null).getLyDo()).isEmpty();

        DocHeader cancelled = header("QDNH", "IMPORT", "DaHuy");
        cancelled.setCancelReason("Hủy do đổi nhu cầu");
        assertThat(mapper.toDto(cancelled, Map.of(), "bỏ qua", null).getLyDo()).isEqualTo("Hủy do đổi nhu cầu");

        DocHeader approved = header("QDXH", "EXPORT", "DaDuyet");
        approved.setExtApprovalDate(LocalDate.of(2026, 10, 1));
        DocumentManagementDto d = mapper.toDto(approved, Map.of(), "bỏ qua", null);
        assertThat(d.getLyDo()).isEmpty();
        assertThat(d.getNgayDuyet()).isEqualTo("2026-10-01");
    }

    @Test
    @DisplayName("trích yếu lấy cột ABSTRACT, thiếu thì rơi về attr ABSTRACT; chưa có loại hàng thì để trống")
    void abstractFallbackAndMissingCategory() {
        DocHeader h = header("QDNH", "IMPORT", "DuThao");
        h.setAbstractText(null);
        DocumentManagementDto d = mapper.toDto(h, Map.of("ABSTRACT", "Từ attr"), null, null);
        assertThat(d.getTrichYeu()).isEqualTo("Từ attr");
        assertThat(d.getLoaiHang()).isNull();
    }
}
