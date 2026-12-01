package com.fis.bpm.client.dto;

import lombok.Data;

import java.time.OffsetDateTime;

/**
 * Mirrors bpm-service {@code com.fis.bpm.read.model.InstanceSummary}.
 * Returned by the read-facade proxy {@code GET /bpm/read/instances}.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Data
public class InstanceSummaryDto {

    /**
     * Process instance id (runtime or historic).
     */
    private String instanceId;

    /**
     * Process definition key.
     */
    private String procDefKey;

    /**
     * Process definition id (version-specific).
     */
    private String procDefId;

    /**
     * Business key linking the instance back to a business record.
     */
    private String businessKey;

    /**
     * Instance start timestamp.
     */
    private OffsetDateTime startTime;

    /**
     * Whether the instance has finished.
     */
    private boolean ended;
}
