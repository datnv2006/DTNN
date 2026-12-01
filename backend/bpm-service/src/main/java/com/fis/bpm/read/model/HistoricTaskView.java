package com.fis.bpm.read.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Read-only view of a Flowable historic user task, used to build approval steps.
 * Source: {@code historyService.createHistoricTaskInstanceQuery()}.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HistoricTaskView {

    /**
     * Historic task instance id — join key to app-level {@code wf_opinion.task_id}.
     */
    private String taskId;

    /**
     * BPMN activity id of the user task — must match a node id in {@code bpmnXml}.
     */
    private String taskDefinitionKey;

    /**
     * Assignee user id (Flowable does not resolve display names — enrichment is business-service's job).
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
     * Task due date (BPMN {@code flowable:dueDate}) — the "Thời gian hết hạn" the FE shows.
     * Null if the user task did not declare a due date.
     */
    private OffsetDateTime dueDate;

    /**
     * Per-task decision (task-local variable {@code decision}) — APPROVED/REJECTED. Independent
     * of the global process variable so approval-history can label each step correctly after a
     * reject-loop. Null for legacy tasks completed before local vars were recorded.
     */
    private String decision;

    /**
     * Per-task comment/reason (task-local variable {@code comment}). Null for legacy tasks.
     */
    private String comment;

    /**
     * Per-task attachment ids (task-local variable {@code attachments}) — business-side
     * {@code DOCUMENT.DOCUMENT_ID} values joined by commas, e.g. {@code "12,13"}. The engine stores
     * them verbatim; resolving ids to file names is business-service's job. Null when the approver
     * attached nothing, or for tasks completed before this variable existed.
     */
    private String attachments;
}
