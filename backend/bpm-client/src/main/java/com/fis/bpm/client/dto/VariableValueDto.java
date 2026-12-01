package com.fis.bpm.client.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Represents a Camunda typed variable used in REST API interactions.
 *
 * @author Phuc Vu Minh
 * @since 26/09/2025
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VariableValueDto {
    
    /**
     * The raw value of the variable.
     * <p>
     * This can be any serializable Java object. For primitive values,
     * it should map to the appropriate Camunda type (e.g., String, Integer, Boolean).
     * </p>
     */
    private Object value;
    
    /**
     * The optional Camunda type name that specifies how the value should be interpreted.
     * <p>
     * Common values include:
     * <ul>
     *   <li>{@code String}</li>
     *   <li>{@code Integer}</li>
     *   <li>{@code Long}</li>
     *   <li>{@code Double}</li>
     *   <li>{@code Boolean}</li>
     *   <li>{@code Date}</li>
     *   <li>{@code Json}</li>
     *   <li>{@code Object}</li>
     * </ul>
     * </p>
     * <p>If omitted, Camunda may infer the type from the Java class of {@link #value}.</p>
     */
    private String type;
    
    /**
     * Additional type metadata providing serialization or object information.
     * <p>
     * For example, when using {@code Object} or {@code Json} types, this may contain:
     * <ul>
     *   <li>{@code objectTypeName}: Fully qualified class name.</li>
     *   <li>{@code serializationDataFormat}: Format identifier (e.g., {@code application/json}).</li>
     * </ul>
     * </p>
     * <p>Optional — may be empty for simple variable types.</p>
     */
    private Map<String, Object> valueInfo;
}
