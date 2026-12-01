package com.fis.bpm.client.dto;

import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Mirrors bpm-service {@code com.fis.bpm.read.model.InstanceState}.
 * Returned by the read-facade proxy {@code GET /bpm/read/instance-state/{instanceId}}.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Data
public class InstanceStateDto {

    /**
     * Process definition id the instance belongs to.
     */
    private String procDefId;

    /**
     * Process definition display name.
     */
    private String processName;

    /**
     * BPMN 2.0 XML of the process definition (nullable — degrade-friendly).
     */
    private String bpmnXml;

    /**
     * Activity ids the token is currently sitting on.
     */
    private List<String> activeActivityIds;

    /**
     * Activity ids already completed.
     */
    private List<String> completedActivityIds;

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
     * True when one or more sub-queries failed on bpm-service and this is a partial response.
     */
    private boolean degraded;

    /**
     * Warning messages describing which sub-query(ies) failed, when {@link #degraded} is true.
     */
    private List<String> warnings;
}
