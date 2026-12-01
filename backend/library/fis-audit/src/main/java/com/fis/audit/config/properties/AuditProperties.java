package com.fis.audit.config.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình tính năng audit (ghi vết thay đổi entity).
 *
 * <pre>
 * audit.enabled=true                        # công tắc tổng (đăng ký Hibernate listener)
 * audit.app-code=FPT                        # mã ứng dụng gắn vào mọi bản tin (AUDIT_CLIENT_APP.APP_CODE)
 * audit.kafka.connection=audit              # tên connection trong messaging.kafka.*
 * audit.kafka.topic=dtnn.audit.entity-change
 * audit.fallback-file-enabled=true          # publish lỗi -> ghi logger 'audit-fallback' để nạp tay lại
 * audit.executor.*                          # thread pool publish bất đồng bộ (sau commit)
 * </pre>
 *
 * <p>Từ 11/08/2026 luồng đổi thành: entity thay đổi → publish JSON sang Kafka → consumer
 * ({@code AuditEventKafkaListener}, chỉ bật ở log-service) đọc về và ghi MongoDB. Đã bỏ tiến trình
 * nền watermark {@code audit.parser.*} vì Kafka đóng luôn vai trò hàng đợi.</p>
 *
 * <p>Phía NHẬN ({@code audit.consumer.*}) không khai ở đây mà đọc bằng {@code @Value} ngay trong
 * bean consumer: class này chỉ được đăng ký khi {@code audit.enabled=true}, còn consumer bật theo
 * cờ riêng.</p>
 *
 * @since 30/06/2026
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "audit")
public class AuditProperties {

    /** Mã ứng dụng dùng chung của mọi service nội bộ DTNN (hanx chốt 16/10/2026). */
    public static final String DEFAULT_APP_CODE = "FPT";

    /** Công tắc tổng cho phía sinh sự kiện (Hibernate listener + publisher). */
    private boolean enabled = false;

    /**
     * Mã ứng dụng gắn vào {@code AuditEventMessage.appCode} của mọi bản tin service này phát.
     * Phải có dòng {@code STATUS=1} trong {@code AUDIT_CLIENT_APP}, nếu không log-service chuyển
     * toàn bộ vết của service sang DLQ.
     */
    private String appCode = DEFAULT_APP_CODE;

    /**
     * Publish thất bại thì ghi 1 dòng JSON vào logger {@code audit-fallback}.
     * Xem appender {@code AUDIT_FALLBACK} trong {@code logback.xml} của từng service.
     */
    private boolean fallbackFileEnabled = true;

    private final Kafka kafka = new Kafka();

    private final Executor executor = new Executor();

    /** Đích Kafka nhận sự kiện audit. */
    @Getter
    @Setter
    public static class Kafka {
        /**
         * Tên connection khai trong {@code messaging.kafka.<name>}.
         * Tách riêng khỏi connection {@code main} để sau này trỏ sang cụm Kafka log tập trung
         * chỉ cần đổi {@code bootstrap-servers} tại đây, không đụng code.
         */
        private String connection = "audit";

        /** Topic nhận sự kiện thay đổi entity. */
        private String topic = "dtnn.audit.entity-change";
    }

    /** Thread pool publish bất đồng bộ (sau commit). */
    @Getter
    @Setter
    public static class Executor {
        private int corePoolSize = 2;
        private int maxPoolSize = 4;
        private int queueCapacity = 2000;
        private String threadNamePrefix = "audit-write-";
    }
}
