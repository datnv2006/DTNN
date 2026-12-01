package com.fis.core.task;

import com.fis.core.config.properties.HttpClientProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.core5.util.TimeValue;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * @author Phuc Vu Minh
 * @since 18/08/2025
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "backend.http.client", name = "idle-monitor-enabled", havingValue = "true")
public class HttpClientIdleMonitorTask {
    
    private final PoolingHttpClientConnectionManager connectionManager;
    private final HttpClientProperties httpClientProperties;
    
    @Scheduled(fixedDelayString = "${backend.http.client.idle-monitor-interval:30s}")
    public void evict() {
        try {
            connectionManager.closeExpired();
            if (!httpClientProperties.getEvictIdle().isZero() && !httpClientProperties.getEvictIdle().isNegative()) {
                connectionManager.closeIdle(TimeValue.ofMilliseconds(httpClientProperties.getEvictIdle().toMillis()));
            }
            log.trace("IdleMonitor - expired & idle connections closed");
        } catch (Exception ex) {
            log.error("IdleMonitor - error: {}", ex.getMessage(), ex);
        }
    }
}
