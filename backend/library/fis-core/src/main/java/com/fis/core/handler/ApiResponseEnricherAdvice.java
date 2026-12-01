package com.fis.core.handler;

import com.fis.common.model.response.ApiResponse;
import com.fis.common.model.response.ResponseMeta;
import com.fis.core.constants.RequestLoggingConstants;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.lang.NonNull;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * Điền khối {@code meta} vào mọi response thành công.
 *
 * <p>Service chỉ gọi {@code ResponseBuilder.ok(data)}; traceId, thời điểm, thời gian xử lý và
 * đường dẫn được gắn ở đây. Đặt tại một chỗ để 84 file controller không phải nhớ điền.
 *
 * <p>Chỉ xử lý nhánh THÀNH CÔNG. Nhánh lỗi ({@code ErrorResponse}) tự mang {@code traceId} lấy từ
 * MDC ngay trong {@code ResponseBuilder} — vì có những chỗ ném lỗi trước khi tới được tầng advice
 * này (vd bộ lọc bảo mật tự ghi JSON ra response stream).
 *
 * @author Phuc Vu Minh
 * @since 15/08/2025
 */
@RestControllerAdvice
@ConditionalOnProperty(
        prefix = "backend.response",
        name = "enrich-enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class ApiResponseEnricherAdvice implements ResponseBodyAdvice<Object> {

    /**
     * Múi giờ gắn vào {@code meta.timestamp} để ra đúng RFC 3339 có offset theo chuẩn liên danh.
     * Trùng với {@code spring.jackson.time-zone: GMT+7} khai trong application.yml của các service.
     */
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Override
    public boolean supports(@NonNull MethodParameter returnType, @NonNull Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body,
                                  @NonNull MethodParameter returnType,
                                  @NonNull MediaType selectedContentType,
                                  @NonNull Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  @NonNull ServerHttpRequest request,
                                  @NonNull ServerHttpResponse response) {
        if (request instanceof ServletServerHttpRequest servletServerHttpRequest) {
            // Case 1: Controller returns ApiResponse<?> directly
            if (body instanceof ApiResponse<?> api) {
                enrich(api, servletServerHttpRequest.getServletRequest());
                return api;
            }

            // Case 2: Controller returns ResponseEntity<ApiResponse<?>>
            if (body instanceof ResponseEntity<?> entity) {
                Object inner = entity.getBody();
                if (inner instanceof ApiResponse<?> api) {
                    enrich(api, servletServerHttpRequest.getServletRequest());
                }
                return entity;
            }
        }

        return body;
    }

    private void enrich(ApiResponse<?> api, HttpServletRequest request) {
        String traceId = (String) request.getAttribute(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE);
        Long startTime = (Long) request.getAttribute(RequestLoggingConstants.START_TIME_ATTRIBUTE);

        OffsetDateTime now = OffsetDateTime.now(ZONE);
        Long duration = (startTime != null) ? (System.currentTimeMillis() - startTime) : null;

        String path = request.getRequestURI();
        String qs = request.getQueryString();
        if (qs != null && !qs.isEmpty()) {
            path = path + "?" + qs;
        }

        api.setMeta(ResponseMeta.builder()
                .traceId(traceId)
                .timestamp(now)
                .duration(duration)
                .path(path)
                .build());
    }
}
