package com.fis.bpm.client.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request payload for {@code POST /bpm/start/variables}. Mirrors bpm-service
 * {@code com.fis.bpm.start.model.VariablesRequest}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkflowVariablesRequest {

    private String processInstanceId;

    private Map<String, Object> variables;
}
