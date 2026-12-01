package com.fis.approval.model;

import java.util.List;

/**
 * Kết quả một thao tác duyệt. Service map {@link State} sang mã trạng thái nó lưu (danh mục {@code APP_STATUS}).
 *
 * @param state            trạng thái hồ sơ SAU thao tác
 * @param fileKey          khoá file hiện hành sau các lượt ký (không ký gì thì giữ nguyên khoá đầu vào)
 * @param processInstanceId instance Flowable (chỉ có khi Gửi duyệt)
 * @param assigned         các bước vừa được giao (đã gửi thông báo)
 * @param warning          thao tác đã ghi nhận nhưng còn việc dở cần báo người dùng (vd chưa giao được bước kế); null = không
 */
public record ApprovalOutcome(State state, String fileKey, String processInstanceId, List<AssignedTask> assigned,
                              String warning) {

    public ApprovalOutcome(State state, String fileKey, String processInstanceId, List<AssignedTask> assigned) {
        this(state, fileKey, processInstanceId, assigned, null);
    }

    public enum State {
        PENDING,
        APPROVED,
        REJECTED
    }
}
