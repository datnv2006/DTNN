package com.fis.configengine.service;

import com.fis.configengine.entity.DocHeader;

/**
 * Chính sách thao tác lấy từ luật ACTION_POLICY trong cấu hình chứng từ.
 */
public interface DocTypePolicyService {

    /** Loại chỉ nhận dữ liệu từ nguồn nghiệp vụ; không soạn thảo qua màn chứng từ động. */
    boolean readOnlyRecord(String docTypeCode);

    /** Khóa nội dung được cho phép sửa riêng trong popup xem văn bản. */
    java.util.List<String> previewFields(String docTypeCode);

    /**
     * Chứng từ bị Từ chối có được sửa lại rồi gửi duyệt lại không. Loại không cho sửa thì người soạn
     * thảo phải nhân bản thành bản Dự thảo mới, bản bị từ chối giữ lại làm vết (quy-uoc-ql-nk.md §3).
     */
    boolean allowEditOnReject(DocHeader docHeader);

    /** Cùng luật theo mã loại chứng từ — FE dùng để ẩn Chỉnh sửa trước khi có bản ghi. */
    boolean allowEditOnReject(String docTypeCode);

    /**
     * Chứng từ đang Chờ duyệt có được Hủy văn bản không. Nhóm Quản lý nhập kho chỉ hủy bản Đã duyệt — Chờ duyệt thì để
     * người duyệt Từ chối (quy-uoc-ql-nk.md §4); xuất hàng, QLCL cho hủy cả Chờ duyệt (lenh-xuat-kho.md BR6).
     */
    boolean allowCancelWhilePending(String docTypeCode);

    /**
     * Gửi duyệt bên ngoài mà vẫn Chờ duyệt (khoá {@code externalStaysPending}): biên bản QLCL vật tư — ghi nhận văn bản bên ngoài rồi nội bộ ký từng chân
     * trong hệ thống (QL-chat-luong/3-Quan-ly-kiem-tra-chat-luong/0-Tong-quan.md, "Gửi duyệt — Vật tư - thiết bị").
     * Loại khác: gửi duyệt bên ngoài là Đã duyệt ngay.
     */
    boolean externalStaysPending(DocHeader docHeader);

    /** Khoá {@code listDateFilterByDay} (context = DIRECTION/METHOD/PROCESS_KEY của bộ lọc; đường chỉ đọc — lỗi cấu hình ⇒ mặc định): lọc cột ngày của danh sách theo ngày (không theo giờ) — vd Biên bản đối chiếu chỉ tiêu CL. */
    boolean listDateFilterByDay(String docTypeCode, java.util.Map<String, String> context);

    /** Khoá {@code pinExempt}: phê duyệt không cần mã PIN ký số (luật có thể khai {@code applyWhen} theo chiều). */
    boolean pinExempt(DocHeader docHeader);

    /** Khoá {@code clearHiddenOnSave}: sửa chứng từ thì trường đang ẩn theo VISIBLE_WHEN bị xoá giá trị đã lưu (mặc định giữ). */
    boolean clearHiddenOnSave(String docTypeCode);

    /** Khoá {@code externalDocNo}: QLVB trả Đã duyệt thì số văn bản QLVB cấp thay số tạm cấp lúc lưu (mặc định chỉ ghi EXT_APPROVAL_NO). */
    boolean externalDocNo(String docTypeCode);

    /** Khoá {@code serialDownload}: chứng từ tải được file serial đã lưu (Xuất hàng theo serial). */
    boolean serialDownload(String docTypeCode, java.util.Map<String, String> context);

    /** Khoá {@code headerKindInTemplate}: đưa cột INSPECTION_KIND của đầu chứng từ vào ngữ cảnh khối {@code if:} của mẫu in. */
    boolean headerKindInTemplate(String docTypeCode, java.util.Map<String, String> context);

    /**
     * Khoá {@code derivedRefDocTypes}: {@code FIELD_KEY → mã loại chứng từ nguồn} để suy ô tham chiếu khoá luôn lúc đọc
     * (vd SAMPLING_MINUTES_NO lấy từ biên bản lấy mẫu cùng luồng). Chưa khai ⇒ map rỗng.
     */
    java.util.Map<String, java.util.List<String>> derivedRefDocTypes(com.fis.configengine.dto.DocTypeConfigDto config,
                                                                       java.util.Map<String, String> context);

    /**
     * Hành vi file Excel "Xuất danh sách" theo ACTION_POLICY (đường chỉ đọc — lỗi cấu hình ⇒ {@link ExportPolicy#OFF}).
     *
     * @param numericCells {@code exportNumericCells}: cột DATA_TYPE=NUMBER ghi ô số có định dạng (mặc định: ô chữ như cũ)
     * @param headerLabels {@code exportHeaderLabels}: giá trị cột của đầu phiếu (không nằm ở DOC_ATTR) ra nhãn như lưới (mặc định: giá trị thô như cũ)
     * @param plainKeys    {@code listPlainValueKeys} (chữ hoa): cột hiện nguyên giá trị — không tra nhãn, không phân cách nghìn
     */
    record ExportPolicy(boolean numericCells, boolean headerLabels, java.util.Set<String> plainKeys) {
        public static final ExportPolicy OFF = new ExportPolicy(false, false, java.util.Set.of());
    }

    ExportPolicy exportPolicy(com.fis.configengine.dto.DocTypeConfigDto config, java.util.Map<String, String> context);

    /**
     * Hình thức ký/duyệt cấu hình ở luật ACTION_POLICY ({@code approvalMethods}, {@code defaultApprovalMethod}) — luật
     * có {@code applyWhen} đúng với {@code context} mới tính, luật sau đè luật trước. {@code methods == null} = chưa khai
     * (giữ hành vi mặc định theo công tắc hệ thống).
     *
     * @param methods       tập con của SIM, USB, REMOTE, EXTERNAL (chữ hoa, không trùng, giữ thứ tự khai)
     * @param defaultMethod hình thức chọn sẵn, thuộc {@code methods}; null nếu không khai
     */
    ApprovalMethodConfig approvalMethodConfig(String docTypeCode, java.util.Map<String, String> context);

    /** Như trên nhưng dùng cấu hình đã nạp — người gọi đã {@code fetch} 1 lần, khỏi nạp lại. */
    ApprovalMethodConfig approvalMethodConfig(com.fis.configengine.dto.DocTypeConfigDto config,
                                              java.util.Map<String, String> context);

    record ApprovalMethodConfig(java.util.List<String> methods, String defaultMethod) {
        public static final ApprovalMethodConfig UNSET = new ApprovalMethodConfig(null, null);
    }
}
