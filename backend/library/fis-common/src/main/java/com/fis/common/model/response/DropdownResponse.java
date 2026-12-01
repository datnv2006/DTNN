package com.fis.common.model.response;

import lombok.*;

/**
 * DTO for dropdown/select options
 * @author system
 * @since 2025-01-29
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DropdownResponse {
    
    /**
     * The value of the option (typically ID)
     */
    private String value;
    
    /**
     * The display text of the option
     */
    private String label;
    
    /**
     * Additional data for the option (optional)
     */
    private Object data;
    
    /**
     * Whether this option is disabled
     */
    private boolean disabled;

    private String code;
    
    /**
     * Constructor for simple value-label pairs
     */
    public DropdownResponse(String value, String label, String code) {
        this.value = value;
        this.label = label;
        this.code = code;
        this.disabled = false;
    }
}
