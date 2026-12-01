package com.fis.bpm.read.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Lightweight summary of a Flowable process instance (running or historic),
 * returned by {@code GET /bpm/read/instances}.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InstanceSummary {

    /**
     * Process instance id (runtime {@code Execution.getId()} or historic {@code HistoricProcessInstance.getId()}).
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
     * Business key linking this instance back to a business record ({@code {entityType}:{entityId}}).
     */
    private String businessKey;

    /**
     * Instance start timestamp.
     */
    private OffsetDateTime startTime;

    /**
     * Whether the instance has finished (true for historic-only instances).
     */
    private boolean ended;
}
