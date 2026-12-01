package com.fis.common.exception;

import java.io.Serial;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
public class CloneFailedException extends RuntimeException {
    
    @Serial
    private static final long serialVersionUID = -585498180921262157L;
    
    public CloneFailedException(String message) {
        super(message);
    }
    
    public CloneFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
