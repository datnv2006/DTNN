package com.fis.security.handler;

import com.fis.common.constants.ResponseMessage;
import com.fis.common.util.JsonUtils;
import com.fis.core.http.ResponseBuilder;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * @author Phuc Vu Minh
 * @since 20/08/2025
 */
public class CustomAuthenticationEntryPoint implements AuthenticationEntryPoint {
    
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex) throws IOException {
        HttpStatus status = HttpStatus.UNAUTHORIZED;
        
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        
        // serializing the response body in JSON
        response.getWriter().write(JsonUtils.toJson(ResponseBuilder.buildErrorResponse(status, ResponseMessage.UNAUTHORIZED, ex.getMessage())));
    }
}
