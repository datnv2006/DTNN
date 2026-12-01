package com.fis.bpm.read.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Aggregated token/diagram state for a single process instance, used by the Monitor screen.
 * Returned by {@code GET /bpm/read/instance-state/{instanceId}}.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InstanceState {

    /**
     * Process definition id the instance belongs to.
     */
    private String procDefId;

    /**
     * Process definition display name ({@code repositoryService.getProcessDefinition(id).getName()}).
     */
    private String processName;

    /**
     * BPMN 2.0 XML of the process definition (immutable per {@link #procDefId}, cached).
     * Nullable if the XML could not be read (degrade gracefully — see {@link #degraded()}).
     */
    private String bpmnXml;

    /**
     * Activity ids the token is currently sitting on ({@code runtimeService.getActiveActivityIds}).
     * Empty when the instance has ended.
     */
    @Builder.Default
    private List<String> activeActivityIds = List.of();

    /**
     * Activity ids that have already completed (historic activity instances with {@code endTime != null}).
     */
    @Builder.Default
    private List<String> completedActivityIds = List.of();

    /**
     * Whether the process instance has ended.
     */
    private boolean ended;

    /**
     * Instance start timestamp.
     */
    private OffsetDateTime startTime;

    /**
     * Business key of the instance.
     */
    private String businessKey;

    /**
     * True when one or more sub-queries failed and the response was degraded (partial data).
     * See phase-07 risk: "1 sub-query lỗi không được làm sập cả response".
     */
    private boolean degraded;

    /**
     * Human-readable warning messages describing which sub-query(ies) failed, when {@link #degraded} is true.
     */
    @Builder.Default
    private List<String> warnings = List.of();
}
