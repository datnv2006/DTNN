package com.fis.bpm.client.model.request;

import com.fis.bpm.client.dto.VariableValueDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 27/09/2025
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskCompleteRequest {
    
    /**
     * Variables to set while completing the task.
     * <p>Key is variable name, value is typed variable descriptor.</p>
     * <p>Example:
     * <pre>
     * variables = Map.of(
     *     "aVariable", new VariableValueDto("aStringValue", "String", Map.of()),
     *     "anotherVariable", new VariableValueDto(42, "Integer", Map.of())
     * );
     * </pre>
     */
    private Map<String, VariableValueDto> variables;
    
    /**
     * If {@code true}, engine responds with variables (HTTP 200) instead of no-content (HTTP 204).
     * <p>Default is {@code false} if omitted.</p>
     */
    private Boolean withVariablesInReturn;
}
