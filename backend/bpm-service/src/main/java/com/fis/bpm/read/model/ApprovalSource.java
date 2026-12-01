package com.fis.bpm.read.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Aggregated raw material for {@code business-service} to build the FE {@code ApprovalHistory} contract.
 * Returned by {@code GET /bpm/read/approval-source}. Contains ONLY engine data — no app-level
 * enrichment (approver display name, role, opinions, signed file) — see
 * {@code decisions/flowable-mapping.md} §3-4.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApprovalSource {

    /**
     * Whether an instance (runtime or historic) was resolved for the requested businessKey.
     * False when the business record has not started a process yet — callers should treat
     * this as "no approval data" (empty steps), not an error.
     */
    private boolean instanceFound;

    /**
     * Process definition display name.
     */
    private String processName;

    /**
     * BPMN 2.0 XML (nullable — degrade-friendly, callers may render a linear diagram instead).
     */
    private String bpmnXml;

    /**
     * Activity ids the token currently sits on (empty when the instance has ended).
     */
    @Builder.Default
    private List<String> activeActivityIds = List.of();

    /**
     * Activity ids already completed.
     */
    @Builder.Default
    private List<String> completedActivityIds = List.of();

    /**
     * Historic user tasks in start-time ascending order — one entry per approval step run.
     */
    @Builder.Default
    private List<HistoricTaskView> historicTasks = List.of();

    /**
     * Process-level historic variables (e.g. {@code decision=APPROVED/REJECTED}, {@code comment}),
     * keyed by variable name. Values are Flowable's raw deserialized type (String/Boolean/Number/etc.).
     */
    @Builder.Default
    private Map<String, Object> decisionVars = Map.of();

    /**
     * Bước duyệt (userTask) theo ĐÚNG version của instance — thứ tự luồng + assignType + nhóm song song.
     * Dùng để dựng bước "chưa tới" ở tab Lịch sử theo version hồ sơ (không phải latest).
     */
    @Builder.Default
    private List<ApprovalStepDef> steps = List.of();

    /**
     * True when one or more sub-queries failed and the response was degraded (partial data).
     */
    private boolean degraded;

    /**
     * Human-readable warning messages describing which sub-query(ies) failed, when {@link #degraded} is true.
     */
    @Builder.Default
    private List<String> warnings = List.of();
}
