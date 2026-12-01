package com.fis.bpm.client.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request payload for the start-facade proxy {@code POST /bpm/start}.
 * Mirrors bpm-service {@code com.fis.bpm.start.model.StartRequest}.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkflowStartRequest {

    /**
     * Process definition key ({@code bpmn:process id}) to start the latest deployed version of.
     */
    private String processKey;

    /**
     * Business key to attach to the new instance, convention {@code {entityType}:{entityId}}.
     */
    private String businessKey;

    /**
     * Process variables to seed the instance with (nullable).
     */
    private Map<String, Object> variables;
}
