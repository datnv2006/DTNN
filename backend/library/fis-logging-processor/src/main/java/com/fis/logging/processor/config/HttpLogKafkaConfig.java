package com.fis.logging.processor.config;

import org.springframework.context.annotation.Configuration;

import com.fis.messaging.constants.KafkaBeanNames;

/**
 * Hằng số Kafka cho luồng log HTTP. Đối xứng với
 * {@code com.fis.audit.config.AuditConsumerConfig} của luồng audit (library/fis-audit).
 *
 * <p>Không khai {@code @EnableMongoRepositories} ở đây — repository Mongo của log HTTP đã được
 * {@link LoggingPersistenceConfig} bật cho package {@code ...processor.repository}.
 *
 * @author system
 * @since 2026-08-11
 */
@Configuration(proxyBeanMethods = false)
public class HttpLogKafkaConfig {

    /**
     * Tên connection trong {@code messaging.kafka.<name>}.
     *
     * <p>PHẢI khớp giá trị {@code logging.processor.kafka.connection} trong cấu hình. Hằng số này
     * dùng để dựng tên bean listener container factory ở compile-time (annotation không nhận
     * giá trị runtime), nên đổi connection trong yml mà không đổi ở đây là listener nghe sai
     * factory → không nhận được bản tin.
     */
    public static final String CONNECTION = "httplog";

    /**
     * Bean listener container factory do {@code KafkaNamedBeansRegistrar} sinh cho connection trên.
     */
    public static final String LISTENER_CONTAINER_FACTORY =
            KafkaBeanNames.Prefix.STRING_LISTENER_CONTAINER_FACTORY + CONNECTION;

    /** Chỉ chứa hằng; Spring vẫn khởi tạo được qua reflection vì {@code proxyBeanMethods = false} (không cần lớp con CGLIB). */
    private HttpLogKafkaConfig() {
    }
}
