package com.fis.integration.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Cấu hình fis-integration (prefix {@code integration}).
 *
 * @author system
 * @since 2026-07-16
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "integration")
public class IntegrationProperties {

    private Idempotency idempotency = new Idempotency();
    private Retry retry = new Retry();
    private Signing signing = new Signing();
    private DeadLetter deadletter = new DeadLetter();
    private Cache cache = new Cache();

    @Data
    public static class Idempotency {
        /** Bật chống trùng (chỉ áp dụng khi endpoint bật + caller truyền idempotencyKey). */
        private boolean enabled = true;
        /** TTL của khóa/kết quả idempotent (giây). */
        private long ttlSeconds = 86400;
        /** Tiền tố khóa Redis. */
        private String keyPrefix = "itg:idem:";
    }

    @Data
    public static class Retry {
        /** Số lần thử tối đa mặc định (endpoint có thể override qua cột RETRY). */
        private int maxAttempts = 3;
        /** Backoff cơ sở (ms). */
        private long backoffMs = 500;
        /** Hệ số nhân backoff mũ. */
        private double multiplier = 2.0;
        /** Jitter ngẫu nhiên tối đa cộng thêm (ms). */
        private long jitterMs = 200;
    }

    @Data
    public static class Signing {
        /** Bật ký số outbound. Mặc định tắt (NoOp). */
        private boolean enabled = false;
        /** Tên header chứa chữ ký. */
        private String header = "X-Signature";
        /** Thuật toán HMAC (vd HmacSHA256). */
        private String algorithm = "HmacSHA256";
        /** Khóa bí mật HMAC (bắt buộc khi enabled=true). */
        private String secret;
    }

    @Data
    public static class DeadLetter {
        /** Bật đẩy message lỗi vào DLQ. */
        private boolean enabled = true;
        /** Engine: KAFKA hoặc RABBIT. */
        private String engine = "KAFKA";
        /** Topic (Kafka) hoặc exchange (Rabbit) đích DLQ. */
        private String destination = "integration.dlq";
    }

    @Data
    public static class Cache {
        /** TTL cache cấu hình endpoint (giây). */
        private long endpointTtlSeconds = 600;
        /** Tiền tố khóa cache endpoint. */
        private String keyPrefix = "itg:endpoint:";
    }
}
