package com.fis.security.handler;

import com.fis.common.constants.ResponseMessage;
import com.fis.core.http.ResponseBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * @author Phuc Vu Minh
 * @since 20/08/2025
 */
@Slf4j
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityExceptionHandler {
    
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Object> handleAuthenticationException(AuthenticationException ex) {
        log.error(ex.getMessage(), ex);
        return ResponseBuilder.error(HttpStatus.UNAUTHORIZED, ResponseMessage.UNAUTHORIZED, ex.getMessage());
    }
    
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> handleNotFoundException(AccessDeniedException ex) {
        log.error(ex.getMessage(), ex);
        return ResponseBuilder.error(HttpStatus.FORBIDDEN, ResponseMessage.FORBIDDEN, ex.getMessage());
    }
}
