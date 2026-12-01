package com.fis.core.config.http;

import com.fis.core.config.properties.HttpClientProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.ConnectionKeepAliveStrategy;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
import org.apache.hc.client5.http.ssl.NoopHostnameVerifier;
import org.apache.hc.client5.http.ssl.TlsSocketStrategy;
import org.apache.hc.client5.http.ssl.TrustAllStrategy;
import org.apache.hc.core5.http.HeaderElement;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.apache.hc.core5.http.message.BasicHeaderElementIterator;
import org.apache.hc.core5.ssl.SSLContextBuilder;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * @author Phuc Vu Minh
 * @since 18/08/2025
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "http.client", name = "enabled", havingValue = "true", matchIfMissing = true)
public class HttpClientConfig {
    
    private final HttpClientProperties httpClientProperties;
    
    @Bean
    public PoolingHttpClientConnectionManager poolingHttpClientConnectionManager() throws Exception {
        // Choose TLS strategy
        TlsSocketStrategy tlsStrategy;
        if (httpClientProperties.isInsecure()) {
            tlsStrategy = new DefaultClientTlsStrategy(
                    SSLContextBuilder.create()
                            .loadTrustMaterial(null, TrustAllStrategy.INSTANCE)
                            .build(),
                    NoopHostnameVerifier.INSTANCE
            );
        } else {
            tlsStrategy = DefaultClientTlsStrategy.createSystemDefault();
        }
        
        ConnectionConfig connConfig = ConnectionConfig.custom()
                .setConnectTimeout(toTimeout(httpClientProperties.getConnectTimeout()))
                .setValidateAfterInactivity(toTimeValue(httpClientProperties.getValidateAfter()))
                .build();
        
        // Build connection manager
        return PoolingHttpClientConnectionManagerBuilder.create()
                .setTlsSocketStrategy(tlsStrategy)
                .setDefaultConnectionConfig(connConfig)
                .setMaxConnTotal(httpClientProperties.getMaxTotal())
                .setMaxConnPerRoute(httpClientProperties.getMaxPerRoute())
                .build();
    }
    
    @Bean
    public ConnectionKeepAliveStrategy connectionKeepAliveStrategy() {
        return (response, context) -> {
            BasicHeaderElementIterator it =
                    new BasicHeaderElementIterator(response.headerIterator(HttpHeaders.KEEP_ALIVE));
            while (it.hasNext()) {
                HeaderElement he = it.next();
                String name = he.getName();
                String value = he.getValue();
                if (value != null && "timeout".equalsIgnoreCase(name)) {
                    try {
                        long seconds = Long.parseLong(value);
                        return TimeValue.ofSeconds(seconds);
                    } catch (NumberFormatException ex) {
                        log.warn("Invalid Keep-Alive timeout value: {}", value, ex);
                    }
                }
            }
            return TimeValue.ofSeconds(httpClientProperties.getDefaultKeepAliveSeconds());
        };
    }
    
    @Bean
    public CloseableHttpClient httpClient(PoolingHttpClientConnectionManager cm,
                                          ConnectionKeepAliveStrategy keepAlive) {
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(toTimeout(httpClientProperties.getConnectionRequestTimeout()))
                .setResponseTimeout(toTimeout(httpClientProperties.getResponseTimeout()))
                .build();
        
        return HttpClients.custom()
                .setConnectionManager(cm)
                .setDefaultRequestConfig(requestConfig)
                .setKeepAliveStrategy(keepAlive)
                .evictExpiredConnections()
                .evictIdleConnections(toTimeValueOrZero(httpClientProperties.getEvictIdle()))
                .setRetryStrategy(NO_STATUS_RETRY)
                .build();
    }

    /**
     * KHÔNG tự gửi lại theo mã HTTP (14/10/2026). Mặc định HttpClient 5 gửi lại 1 lần sau 1s khi nhận
     * 429/503 — KỂ CẢ POST: gateway SMS trả 503 là bị gọi 2 lần mỗi lượt (đo trên DEV), mà gửi lại là việc
     * của tầng trên (fis-integration RETRY, notify RETRY_NUMBER) — hai tầng chồng nhau thì số lần gọi thật
     * không ai đếm được. Giữ nguyên retry khi rớt kết nối (chỉ với request idempotent) như mặc định.
     */
    static final DefaultHttpRequestRetryStrategy NO_STATUS_RETRY = new DefaultHttpRequestRetryStrategy() {
        @Override
        public boolean retryRequest(HttpResponse response, int execCount, HttpContext context) {
            return false;
        }
    };
    
    // region Helpers
    
    private static Timeout toTimeout(Duration d) {
        long ms = Math.max(1L, d.toMillis());
        return Timeout.ofMilliseconds(ms);
    }
    
    private static TimeValue toTimeValue(Duration d) {
        long ms = Math.max(1L, d.toMillis());
        return TimeValue.ofMilliseconds(ms);
    }
    
    private static TimeValue toTimeValueOrZero(Duration d) {
        if (d == null || d.isZero() || d.isNegative()) {
            return TimeValue.ZERO_MILLISECONDS;
        }
        return toTimeValue(d);
    }
    
    // endregion
}
