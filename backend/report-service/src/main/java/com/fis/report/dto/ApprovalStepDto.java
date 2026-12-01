package com.fis.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một bước trong chuỗi ký — dựng từ BPMN (các bước) chồng với {@code DOC_SIGNATURE} (đã ký) và task
 * đang mở của Flowable (đang chờ ai).
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ApprovalStepDto {

    private Integer signOrder;
    private String taskDefKey;
    private String name;
    private String signRole;

    /** {@code SIGNED} · {@code CURRENT} (đang chờ xử lý) · {@code PENDING} (chưa tới lượt). */
    private String state;

    private String signerName;
    private String signedAt;

    /** Có giá trị khi {@code state=CURRENT}: id task để gọi claim/complete. */
    private String taskId;

    /** Người được gán đích danh (chế độ MANUAL); null thì xem {@link #candidateGroup}. */
    private String assignee;

    /** Nhóm ứng viên (chế độ ROLE_SCOPE) — phải Nhận việc trước khi duyệt. */
    private String candidateGroup;
}
