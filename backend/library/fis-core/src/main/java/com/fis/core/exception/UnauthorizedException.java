package com.fis.core.exception;

import java.io.Serial;

/**
 * @author Phuc Vu Minh
 * @since 26/09/2025
 */
public class UnauthorizedException extends RuntimeException {
    
    @Serial
    private static final long serialVersionUID = 1373447245453306719L;
    
    public UnauthorizedException(String message) {
        super(message);
    }
    
    public UnauthorizedException(String message, Throwable cause) {
        super(message, cause);
    }
}
