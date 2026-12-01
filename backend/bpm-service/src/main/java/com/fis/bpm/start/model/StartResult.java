package com.fis.bpm.start.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Result of starting a process instance — returned by {@code POST /bpm/start}.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StartResult {

    /**
     * Engine process instance id of the newly created instance.
     */
    private String processInstanceId;

    /**
     * Business key attached to the instance, convention {@code {entityType}:{entityId}}.
     */
    private String businessKey;

    /**
     * Process definition id (version-specific) the instance was started from.
     */
    private String processDefinitionId;
}
