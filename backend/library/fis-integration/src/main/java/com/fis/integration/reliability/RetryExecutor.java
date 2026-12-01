package com.fis.integration.reliability;

import com.fis.integration.config.properties.IntegrationProperties;
import com.fis.integration.model.EndpointConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * Thực thi lời gọi có retry backoff mũ + jitter (tự viết — repo chưa có Resilience4j).
 * Chỉ thử lại với lỗi tạm thời (không thử lại 4xx).
 *
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RetryExecutor {

    private final IntegrationProperties properties;

    /**
     * @param cfg      cấu hình endpoint (retry có thể override cấu hình mặc định)
     * @param supplier hành động gọi bên thứ 3
     * @return kết quả của supplier
     */
    public <T> T call(EndpointConfig cfg, Supplier<T> supplier) {
        IntegrationProperties.Retry r = properties.getRetry();
        int maxAttempts = (cfg.getRetry() != null && cfg.getRetry() > 0) ? cfg.getRetry() : r.getMaxAttempts();
        if (maxAttempts < 1) {
            maxAttempts = 1;
        }

        RuntimeException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return supplier.get();
            } catch (RuntimeException ex) {
                last = ex;
                if (attempt >= maxAttempts || !isRetryable(ex)) {
                    break;
                }
                long delay = backoffMillis(r, attempt);
                log.warn("Gọi bên thứ 3 lỗi (lần {}/{}), thử lại sau {}ms: {}",
                        attempt, maxAttempts, delay, ex.getMessage());
                sleep(delay);
            }
        }
        throw last;
    }

    private boolean isRetryable(RuntimeException ex) {
        // Không thử lại lỗi client 4xx (sai request/không quyền...); thử lại phần còn lại
        // (timeout/kết nối/5xx — biểu hiện qua ResourceAccessException/HttpServerErrorException).
        return !(ex instanceof HttpClientErrorException);
    }

    private long backoffMillis(IntegrationProperties.Retry r, int attempt) {
        double base = r.getBackoffMs() * Math.pow(r.getMultiplier(), attempt - 1.0);
        long jitter = r.getJitterMs() > 0 ? ThreadLocalRandom.current().nextLong(r.getJitterMs() + 1) : 0;
        return (long) base + jitter;
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
