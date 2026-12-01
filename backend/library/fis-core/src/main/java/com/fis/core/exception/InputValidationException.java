package com.fis.core.exception;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class InputValidationException extends RuntimeException {
    
    @Serial
    private static final long serialVersionUID = -1099485362163686833L;
    
    private final String fieldName;
    private final String errorMessage;
    
    public InputValidationException(String fieldName, String errorMessage) {
        super(String.format("Validation failed for field '%s': %s", fieldName, errorMessage));
        this.fieldName = fieldName;
        this.errorMessage = errorMessage;
    }
}
