package com.fis.category.service.impl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.util.List;

/**
 * Gọi report-service lấy cây menu báo cáo ĐẦY ĐỦ ({@code GET /api/report-functions/menu/all}, không lọc
 * quyền) để gộp vào sidebar.
 *
 * <p>Chuyển tiếp header {@code Authorization} của request đang xử lý (cùng cách bpm-client
 * {@code ClientTokenRelayInterceptor}): report-service bật xác thực thì vẫn nhận ra người gọi.</p>
 *
 * <p>Lỗi gì (report-service sập, timeout, 401, JSON lạ) cũng trả cây RỖNG và ghi WARN: sidebar chỉ mất
 * nhánh báo cáo, phần {@code MENU_ITEM} vẫn hiện. Timeout ngắn vì sidebar chặn lúc mở app.</p>
 */
@Slf4j
@Component
public class ReportMenuClient {

    static final String MENU_ALL_PATH = "/api/report-functions/menu/all"; // NOSONAR java:S1075 — đường dẫn cố định của API report-service; host cấu hình qua REPORT_SERVICE_URI

    private final RestClient restClient;

    public ReportMenuClient(RestClient.Builder restClientBuilder,
                            // Cùng biến với api-gateway (gateway-routes.yml): KHÔNG kèm hậu tố /api.
                            @Value("${REPORT_SERVICE_URI:http://report-service-api:8095}") String baseUrl,
                            @Value("${menu.sidebar.report-timeout:3s}") Duration timeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        this.restClient = restClientBuilder.clone().baseUrl(baseUrl).requestFactory(requestFactory).build();
    }

    /** Cây báo cáo đầy đủ; gọi hỏng trả {@code List.of()}. */
    public List<ReportNode> fetchAll() {
        try {
            Envelope body = restClient.get()
                    .uri(MENU_ALL_PATH)
                    .headers(headers -> {
                        String authorization = currentAuthorization();
                        if (StringUtils.hasText(authorization)) {
                            headers.set(HttpHeaders.AUTHORIZATION, authorization);
                        }
                    })
                    .retrieve()
                    .body(Envelope.class);
            return body == null || body.data() == null ? List.of() : body.data();
        } catch (RestClientException e) {
            log.warn("Khong lay duoc cay menu bao cao tu report-service, sidebar bo nhanh bao cao: {}", e.getMessage());
            return List.of();
        }
    }

    private static String currentAuthorization() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            return servletAttributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
        }
        return null;
    }

    /** Khớp {@code ReportMenuNodeDto} của report-service: {@code type} GROUP | REPORT. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReportNode(String type, String code, String name, List<ReportNode> children) {
    }

    /** Vỏ {@code ApiResponse} ({@code data} · {@code message} · {@code meta}) — chỉ cần {@code data}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope(List<ReportNode> data) {
    }
}
