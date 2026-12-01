package com.fis.core.exception;

import java.io.Serial;

/**
 * @author Phuc Vu Minh
 * @since 26/09/2025
 */
public class BadRequestException extends RuntimeException {
    
    @Serial
    private static final long serialVersionUID = -3884778764998497867L;
    
    public BadRequestException(String message) {
        super(message);
    }
    
    public BadRequestException(String message, Throwable cause) {
        super(message, cause);
    }
}
