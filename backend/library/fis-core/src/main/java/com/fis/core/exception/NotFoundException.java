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
public class NotFoundException extends RuntimeException {
    
    @Serial
    private static final long serialVersionUID = 4490186938753511644L;
    
    private final String resourceName;
    private final String fieldName;
    private final transient Object fieldValue;
    
    public NotFoundException(String message) {
        super(message);
        this.resourceName = null;
        this.fieldName = null;
        this.fieldValue = null;
    }
    
    public NotFoundException(String message, Throwable cause) {
        super(message, cause);
        this.resourceName = null;
        this.fieldName = null;
        this.fieldValue = null;
    }
    
    public NotFoundException(String resourceName, String fieldName, Object fieldValue) {
        super(String.format("%s not found with %s : '%s'", resourceName, fieldName, fieldValue));
        this.resourceName = resourceName;
        this.fieldName = fieldName;
        this.fieldValue = fieldValue;
    }
}
