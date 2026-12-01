package com.fis.approval.sim;

import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Trả {@link SimSignException} đúng mã HTTP. Phải đứng TRƯỚC {@code GlobalExceptionHandler} (bắt mọi
 * {@code RuntimeException} về 500) nên {@code HIGHEST_PRECEDENCE}; chỉ bắt đúng loại này, không đụng lỗi khác.
 *
 * <p>Đường proxy {@code /sim-sign/proxy/**} trả thẳng JSON của đặc tả (RFC 9457 {@code application/problem+json},
 * FE đọc {@code detail}); các đường còn lại dùng khuôn lỗi chuẩn của service.</p>
 */
@Slf4j
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class SimSignExceptionAdvice {

    static final String PROXY_MARK = "/sim-sign/proxy/";

    private final MessageHelper messageHelper;

    @ExceptionHandler(SimSignException.class)
    public ResponseEntity<Object> handle(SimSignException e, HttpServletRequest request) {
        String detail = messageHelper.getMessage(e.messageKey(), e.args());
        log.warn("Ký số SIM {} {}: {} — {}", request.getMethod(), request.getRequestURI(), e.code(), detail);
        if (request.getRequestURI().contains(PROXY_MARK)) {
            Map<String, Object> problem = new LinkedHashMap<>();
            problem.put("type", "about:blank");
            problem.put("title", e.code());
            problem.put("status", e.status().value());
            problem.put("detail", detail);
            problem.put("errorCode", e.code());
            return ResponseEntity.status(e.status()).contentType(MediaType.parseMediaType("application/problem+json"))
                    .body(problem);
        }
        HttpStatus status = e.status();
        return ResponseBuilder.error(status, status.getReasonPhrase(), detail, e.code(), null);
    }
}
