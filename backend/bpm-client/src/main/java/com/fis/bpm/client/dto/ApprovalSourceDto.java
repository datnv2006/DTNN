package com.fis.bpm.client.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Mirrors bpm-service {@code com.fis.bpm.read.model.ApprovalSource}.
 * Returned by the read-facade proxy {@code GET /bpm/read/approval-source}.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Data
public class ApprovalSourceDto {

    /**
     * Whether an instance (runtime or historic) was resolved for the requested businessKey.
     * False means the business record has not started a process yet.
     */
    private boolean instanceFound;

    /**
     * Process definition display name.
     */
    private String processName;

    /**
     * BPMN 2.0 XML (nullable).
     */
    private String bpmnXml;

    /**
     * Activity ids the token currently sits on.
     */
    private List<String> activeActivityIds;

    /**
     * Activity ids already completed.
     */
    private List<String> completedActivityIds;

    /**
     * Historic user tasks in start-time ascending order.
     */
    private List<HistoricTaskViewDto> historicTasks;

    /**
     * Process-level historic variables (e.g. {@code decision}, {@code comment}), keyed by variable name.
     */
    private Map<String, Object> decisionVars;

    /**
     * Bước duyệt (userTask) theo ĐÚNG version của instance — dùng dựng bước "chưa tới" ở tab Lịch sử
     * theo version hồ sơ (không phải latest). Có thể null với response cũ.
     */
    private List<ApprovalStepDefDto> steps;

    /**
     * True when one or more sub-queries failed on bpm-service and this is a partial response.
     */
    private boolean degraded;

    /**
     * Warning messages describing which sub-query(ies) failed, when {@link #degraded} is true.
     */
    private List<String> warnings;
}
