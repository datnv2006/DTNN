package com.fis.bpm.client.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Configuration properties for BPM Engine REST client.
 *
 * @author Phuc Vu Minh
 * @since 24/09/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "bpm.client")
public class BpmClientProperties {
    
    /**
     * Enable/disable BPM rest client auto configuration.
     */
    private boolean restClientEnabled = true;
    
    /**
     * Base URL tới bpm-service, vd {@code http://bpm-service-api:8086}.
     *
     * <p>Mọi lời gọi ghép thẳng đường dẫn facade ({@code /bpm/deploy}, {@code /bpm/read/**},
     * {@code /bpm/task/**}, {@code /bpm/start}) vào URL này. <b>KHÔNG còn {@code engineRestPath}</b>:
     * bpm-service chạy {@code flowable-spring-boot-starter-process}, không có
     * {@code -starter-rest}, nên {@code /engine-rest} KHÔNG tồn tại. Thuộc tính cũ là di sản thời
     * Camunda; giữ lại chỉ khiến baseUrl của RestClient trỏ vào 404.
     */
    private String baseUrl;
    
    /**
     * Authentication mode for outgoing requests: NONE, BASIC, or BEARER.
     */
    private AuthMode authMode = AuthMode.NONE;
    
    /**
     * Basic authentication settings. Only used when authMode = BASIC.
     */
    private Basic basic = new Basic();
    
    /**
     * Default headers to add to every request (optional).
     */
    private Map<String, String> defaultHeaders = new LinkedHashMap<>();
    
    /**
     * Extra interceptors (FQCN). Each entry should be a ClientHttpRequestInterceptor.<br>
     * Will attempt to get bean from context; if not found, instantiate reflectively.
     */
    private List<String> interceptors = new ArrayList<>();

    /**
     * Chỉ có tác dụng khi {@code auth-mode: NONE}: request đi ra CHƯA có {@code Authorization} (không có token người
     * dùng để chuyển tiếp — callback máy-với-máy như QLVB, luồng @Async/@Scheduled) thì gắn token client-credentials
     * của service (cần {@code keycloak.client-credentials.enabled=true}). Đứng CUỐI chuỗi, sau
     * {@code ClientTokenRelayInterceptor}, nên có token người dùng thì vẫn ưu tiên token người dùng.
     * Mặc định {@code false} — giữ hành vi cũ (gọi không token ⇒ bpm trả 401).
     */
    private boolean serviceTokenFallback = false;
    
    /**
     * Fallback client connect timeout.
     */
    private Duration connectTimeout = Duration.ofSeconds(5);
    
    /**
     * Fallback client read timeout.
     */
    private Duration readTimeout = Duration.ofSeconds(30);
    
    /**
     * Enable buffering to allow logging interceptors to read body multiple times.
     */
    private boolean bufferingEnabled = true;

    /**
     * Supported authentication modes.
     */
    public enum AuthMode {
        NONE, BASIC, BEARER
    }

    /**
     * Basic Authentication credentials.
     */
    @Data
    public static class Basic {
        /**
         * Username for Basic authentication.
         */
        private String username;

        /**
         * Password for Basic authentication.
         */
        private String password;
    }
}
