package com.fis.approval.resolve;

/**
 * Một dòng {@code WF_APPROVER_ASSIGNMENT} — cấu hình ĐÈ người ký của 1 bước. Không có dòng nào thì người ký lấy
 * thẳng từ quy trình ({@code signRole}/{@code scopeLevel} của userTask — màn Thiết kế quy trình).
 *
 * @param businessKey {@code '*'} = mọi hồ sơ của quy trình; khoá cụ thể đè dòng {@code '*'}
 */
public record ApproverOverride(String businessKey, String taskDefKey, String assignMode, String signRole,
                               String scopeLevel, String assignee) {

    public static final String TEMPLATE_KEY = "*";
    /** {@code TASK_DEF_KEY='*'} = áp dụng cho mọi bước của quy trình (chỉ dùng cho test/override khẩn cấp). */
    public static final String WILDCARD_TASK_KEY = "*";

    /** Chỉ định đích danh {@code assignee}. */
    public static final String MODE_MANUAL = "MANUAL";
    /** Vai trò × cấp đơn vị (đè giá trị khai trong BPMN). */
    public static final String MODE_ROLE_SCOPE = "ROLE_SCOPE";
    /** Người lập (người Gửi duyệt). */
    public static final String MODE_CREATOR = "CREATOR";
}
