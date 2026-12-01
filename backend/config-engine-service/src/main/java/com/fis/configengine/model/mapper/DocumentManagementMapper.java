package com.fis.configengine.model.mapper;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.constants.DocumentManagementConstants;
import com.fis.configengine.dto.DocumentManagementDto;
import com.fis.configengine.entity.DocHeader;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;

import static com.fis.configengine.constants.DocumentManagementConstants.*;

/**
 * Dòng danh sách văn bản từ chứng từ động ({@code DOC_HEADER} + {@code DOC_ATTR}). Hai loại chứng từ đặt cùng một thông tin ở
 * hai khoá khác nhau:
 *
 * <table>
 *   <tr><th></th><th>{@code QDNH} (nhập)</th><th>{@code QDXH} (xuất)</th></tr>
 *   <tr><td>Số văn bản</td><td>{@code DOC_NO}</td><td>attr {@code DECISION_NO}</td></tr>
 *   <tr><td>Văn bản căn cứ</td><td>{@code DECISION_NO} · {@code PARENT_DECISION_LEVEL} · {@code DECISION_SIGN_DATE}</td>
 *       <td>{@code PARENT_DECISION_NO} · {@code PARENT_ISSUER_LEVEL} · {@code PARENT_DECISION_DATE}</td></tr>
 *   <tr><td>Loại văn bản</td><td>{@code DECISION_KIND}</td><td>(không có)</td></tr>
 * </table>
 *
 * <p>Dùng chung: Hình thức = cột {@code METHOD}; Loại hàng = attr {@code GOODS_CATEGORY_CODE}; Trích yếu = cột
 * {@code ABSTRACT}; Cấp thực hiện {@code ISSUER_LEVEL}; Ngày / Đơn vị ban hành = {@code DOC_DATE} / {@code ISSUING_ORG_NAME}.</p>
 */
@Component
public class DocumentManagementMapper {

    private static final java.util.Set<String> UNISSUED_STATUSES = java.util.Set.of(AppConstants.ApprovalStatus.DRAFT,
            AppConstants.ApprovalStatus.PENDING, AppConstants.ApprovalStatus.REJECTED, AppConstants.ApprovalStatus.CANCELLED);

    /**
     * @param attrs           {@code DOC_ATTR} của chứng từ (có thể thiếu)
     * @param rejectReason    lý do QLVB từ chối ({@code DOC_SIGNATURE}); chỉ dùng khi Từ chối
     * @param executionStatus Trạng thái thực hiện từ {@code DocExecutionStatusService}; {@code null} (loại không theo dõi) coi như Chưa
     */
    public DocumentManagementDto toDto(DocHeader h, Map<String, String> attrs, String rejectReason,
                                       String executionStatus) {
        Map<String, String> a = attrs == null ? Map.of() : attrs;
        boolean xuat = DOC_TYPE_XUAT.equals(h.getDocTypeCode());
        // Văn bản nhập (QDNH, Tờ trình…) chưa ban hành (Dự thảo / Chờ duyệt / Từ chối / Hủy): số văn bản do QLVB cấp khi duyệt
        // nên chưa có (DOC_NO lúc này là số tạm), và văn bản chưa có hiệu lực nên Chưa thực hiện — kể cả bản thay thế đã ghép
        // vào nhánh đang chạy (quan-ly-van-ban.md § Cột hiển thị)
        boolean unissued = !xuat && UNISSUED_STATUSES.contains(h.getApprovalStatus());
        String phanLoai = a.get(ATTR_PHAN_LOAI);
        return DocumentManagementDto.builder()
                .id(h.getDocHeaderId())
                .docTypeCode(h.getDocTypeCode())
                .nhapXuat(DocumentManagementConstants.nhapXuatOf(h.getDirection()))
                .loaiHang(a.get(AppConstants.GOODS_CATEGORY_ATTR_KEY))
                .hinhThuc(h.getMethod())
                .phanLoai(phanLoai == null || phanLoai.isBlank() ? PHAN_LOAI_DEFAULT : phanLoai)
                .loaiQd(xuat ? null : a.get(ATTR_DECISION_KIND))
                .documentNo(documentNoOf(h, a, xuat, unissued))
                .capThucHien(capLabel(a.get(ATTR_ISSUER_LEVEL)))
                .ngayBanHanh(a.get(ATTR_DOC_DATE))
                .donViBanHanh(a.get(ATTR_ISSUING_ORG))
                .trichYeu(h.getAbstractText() != null ? h.getAbstractText() : a.get(ATTR_ABSTRACT))
                .soVbCanCu(a.get(xuat ? ATTR_XUAT_PARENT_NO : ATTR_DECISION_NO))
                .capVbCanCu(capLabel(a.get(xuat ? ATTR_XUAT_PARENT_LEVEL : ATTR_PARENT_LEVEL)))
                .ngayVbCanCu(a.get(xuat ? ATTR_XUAT_PARENT_DATE : ATTR_PARENT_DATE))
                .trangThai(h.getApprovalStatus())
                .trangThaiThucHien(executionStatus == null || unissued ? AppConstants.ExecutionStatus.NOT_STARTED : executionStatus)
                .lyDo(lyDoOf(h, rejectReason))
                .source(SOURCE_SOAN_THAO)
                .ngayDuyet(h.getExtApprovalDate() == null ? null : h.getExtApprovalDate().toString())
                .createdBy(h.getCreatedBy())
                .createdAt(h.getCreatedAt())
                .updatedAt(h.getUpdatedAt())
                .build();
    }

    /**
     * Cấp ban hành về nhãn thống nhất. {@code QDNH} lưu nhãn ("Cấp Bộ"…), {@code QDXH} lưu mã số của {@code AP_DOMAIN}
     * {@code ORG_LEVEL} (1 = Nhà nước … 4 = Chi cục); nguồn đồng bộ còn có thể trả mã chữ ({@code CHI_CUC}…). Giá trị lạ giữ nguyên.
     */
    static String capLabel(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        return switch (value.toUpperCase(Locale.ROOT)) {
            case "1", "NHA_NUOC" -> "Cấp Nhà Nước";
            case "2", "BO" -> "Cấp Bộ";
            case "3", "CUC" -> "Cấp Cục";
            case "4", "CHI_CUC" -> "Cấp Chi Cục";
            default -> value;
        };
    }

    /** Số văn bản: xuất đọc attr {@code DECISION_NO}; nhập chưa ban hành chưa có số (DOC_NO là số tạm). */
    private static String documentNoOf(DocHeader h, Map<String, String> a, boolean xuat, boolean unissued) {
        if (xuat) {
            return a.get(ATTR_DECISION_NO);
        }
        return unissued ? null : h.getDocNo();
    }

    private static String lyDoOf(DocHeader h, String rejectReason) {
        if (AppConstants.ApprovalStatus.REJECTED.equals(h.getApprovalStatus())) {
            return rejectReason == null ? "" : rejectReason;
        }
        if (AppConstants.ApprovalStatus.CANCELLED.equals(h.getApprovalStatus())) {
            return h.getCancelReason() == null ? "" : h.getCancelReason();
        }
        return "";
    }
}
