package com.fis.notification.exception;

import java.io.Serial;

/**
 * @author Phuc Vu Minh
 * @since 28/10/2025
 */
public class EmailException extends RuntimeException {
    
    @Serial
    private static final long serialVersionUID = 7385114176050346453L;
    
    public EmailException(String message) {
        super(message);
    }
    
    public EmailException(String message, Throwable cause) {
        super(message, cause);
    }
}
