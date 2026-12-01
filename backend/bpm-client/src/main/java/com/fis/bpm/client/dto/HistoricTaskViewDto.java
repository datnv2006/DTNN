package com.fis.bpm.client.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * Mirrors bpm-service {@code com.fis.bpm.read.model.HistoricTaskView}.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Data
public class HistoricTaskViewDto {

    /**
     * Historic task instance id — join key to app-level {@code wf_opinion.task_id}.
     */
    private String taskId;

    /**
     * BPMN activity id of the user task.
     */
    private String taskDefinitionKey;

    /**
     * Assignee user id.
     */
    private String assignee;

    /**
     * Task start timestamp.
     */
    private OffsetDateTime startTime;

    /**
     * Task end timestamp (null if still open).
     */
    private OffsetDateTime endTime;

    /**
     * Task due date (BPMN {@code flowable:dueDate}) — "Thời gian hết hạn". Null nếu userTask
     * không khai hạn.
     */
    private OffsetDateTime dueDate;

    /**
     * Quyết định của CHÍNH task này (task-local variable) — APPROVED/REJECTED. Tách khỏi biến
     * process toàn cục để lịch sử suy đúng trạng thái từng bước sau vòng lặp từ chối. Null với
     * dữ liệu cũ (task hoàn tất trước khi ghi local var).
     */
    private String decision;

    /**
     * Ý kiến/lý do của chính task này (task-local variable). Null với dữ liệu cũ.
     */
    private String comment;

    /**
     * Tệp người duyệt đính kèm ở chính task này (task-local variable) — chuỗi {@code DOCUMENT_ID}
     * nối bằng dấu phẩy, vd {@code "12,13"}. Engine chỉ giữ nguyên chuỗi; việc tra id ra tên tệp
     * thuộc về business-service. Null khi không đính kèm gì, hoặc với task hoàn tất trước khi có
     * biến này.
     */
    private String attachments;
}
