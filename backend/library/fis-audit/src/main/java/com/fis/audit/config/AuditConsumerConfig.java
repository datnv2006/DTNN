package com.fis.audit.config;

import com.fis.messaging.constants.KafkaBeanNames;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

/**
 * Bật Mongo repositories cho {@code audit_log}/{@code table_log}/{@code column_log}.
 *
 * <p>Không đặt {@code @ConditionalOnProperty} ở đây: repository phải sẵn sàng cho cả service chỉ ĐỌC
 * (màn S11 tra cứu) lẫn service vừa đọc vừa consume. Bật/tắt phần NHẬN message nằm ở
 * {@link com.fis.audit.listener.AuditEventKafkaListener} qua {@code audit.consumer.enabled};
 * bật/tắt API tra cứu ở {@link com.fis.audit.controller.AuditLogController} qua
 * {@code audit.api.enabled}.</p>
 *
 * <p>Package Mongo ({@code repository.mongo}) tách rời khỏi package JPA ({@code repository.jpa},
 * xem {@link AuditPersistenceConfig}) một cách CÓ CHỦ Ý: để chung một package thì
 * {@code @EnableJpaRepositories} và {@code @EnableMongoRepositories} cùng quét một chỗ, phải trông
 * chờ vào cơ chế strict-detection của Spring Data để phân loại. Tách package là ràng buộc tường minh.</p>
 *
 * @since 11/08/2026
 */
@Configuration(proxyBeanMethods = false)
@EnableMongoRepositories(basePackages = "com.fis.audit.repository.mongo")
public class AuditConsumerConfig {

    /**
     * Tên connection Kafka dùng cho audit — phải khớp {@code messaging.kafka.<name>} trong yml và
     * {@code audit.kafka.connection} phía producer.
     *
     * <p>Lệch tên sẽ làm ứng dụng chết lúc khởi động với lỗi
     * {@code No bean named 'kafkaListenerContainerFactory#string#...'} — hỏng ồn ào, không âm thầm.</p>
     */
    public static final String CONNECTION = "audit";

    /**
     * Bean listener container factory nhận payload dạng {@code String}.
     * Do {@code KafkaNamedBeansRegistrar} đăng ký cho từng connection.
     */
    public static final String LISTENER_CONTAINER_FACTORY =
            KafkaBeanNames.Prefix.STRING_LISTENER_CONTAINER_FACTORY + CONNECTION;

    /** Chỉ chứa hằng; Spring vẫn khởi tạo được qua reflection vì {@code proxyBeanMethods = false} (không cần lớp con CGLIB). */
    private AuditConsumerConfig() {
    }
}
