package com.fis.bpm.client.dto;

import lombok.Data;

/**
 * Mirrors bpm-service {@code com.fis.bpm.start.model.StartResult}.
 * Returned by the start-facade proxy {@code POST /bpm/start}.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
public class StartResultDto {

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
