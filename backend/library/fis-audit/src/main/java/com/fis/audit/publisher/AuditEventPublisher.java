package com.fis.audit.publisher;

import com.fis.audit.config.properties.AuditProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.common.model.audit.AuditEventMessage;
import com.fis.messaging.core.MessagePublisher;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Đẩy sự kiện thay đổi entity sang Kafka.
 *
 * <p>Thay cho việc ghi thẳng MongoDB trước đây: bên nhận ({@code AuditEventKafkaListener}, chỉ bật ở
 * log-service) mới là nơi ghi {@code audit_log}/{@code table_log}/{@code column_log}. Tách như vậy để về sau chuyển
 * sang hệ thống log tập trung chỉ cần đổi cấu hình Kafka.</p>
 *
 * <p><b>Không bao giờ ném exception ra ngoài.</b> Lỗi ghi vết không được phép làm hỏng nghiệp vụ —
 * publish thất bại thì rơi xuống logger {@code audit-fallback} (file riêng, mỗi dòng đúng 1 JSON
 * payload) để nạp lại bằng {@code kafka-console-producer} khi Kafka hồi phục.</p>
 *
 * @since 11/08/2026
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "audit", name = "enabled", havingValue = "true")
public class AuditEventPublisher {

    /**
     * Logger dành riêng cho đường phục hồi. Tên này phải khớp {@code <logger name="audit-fallback">}
     * trong {@code logback.xml}; pattern ở đó cố tình chỉ có {@code %msg%n} nên mỗi dòng là JSON hợp lệ.
     */
    private static final Logger FALLBACK = LoggerFactory.getLogger("audit-fallback");

    private final ObjectProvider<MessagePublisher> messagePublisherProvider;
    private final ObjectMapper objectMapper;
    private final AuditProperties properties;

    public AuditEventPublisher(ObjectProvider<MessagePublisher> messagePublisherProvider,
                               ObjectMapper objectMapper,
                               AuditProperties properties) {
        this.messagePublisherProvider = messagePublisherProvider;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /**
     * Phát một lô sự kiện (gom theo transaction) sang Kafka. Mỗi sự kiện là một message riêng.
     *
     * @param events danh sách sự kiện; null/rỗng thì bỏ qua
     */
    public void publish(List<AuditEventMessage> events) {
        if (events == null || events.isEmpty()) {
            return;
        }
        MessagePublisher publisher = messagePublisherProvider.getIfAvailable();
        if (publisher == null) {
            log.warn("Không có MessagePublisher — {} sự kiện audit rơi xuống file fallback", events.size());
            events.forEach(this::writeFallback);
            return;
        }
        for (AuditEventMessage event : events) {
            publishOne(publisher, event);
        }
    }

    private void publishOne(MessagePublisher publisher, AuditEventMessage event) {
        AuditProperties.Kafka cfg = properties.getKafka();
        try {
            // headers = null có chủ ý: nhánh có headers của DefaultMessagePublisher dùng
            // executeInTransaction() -> đòi producer có transactional.id. Mọi thông tin đã nằm trong payload.
            publisher.publishToKafka(cfg.getConnection(), cfg.getTopic(), event.partitionKey(), event, null);
        } catch (Exception ex) {
            log.warn("Publish audit event {} lên topic {} thất bại: {}",
                    event.getEventId(), cfg.getTopic(), ex.getMessage());
            writeFallback(event);
        }
    }

    /** Ghi JSON của sự kiện vào file fallback để nạp tay lại sau. */
    private void writeFallback(AuditEventMessage event) {
        if (!properties.isFallbackFileEnabled()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(event);
            FALLBACK.error(json);
        } catch (Exception ex) {
            // hết đường cứu: chỉ còn cách log lỗi, tuyệt đối không ném ngược ra luồng nghiệp vụ
            log.error("Không serialize được audit event {} để ghi fallback: {}",
                    event.getEventId(), ex.getMessage());
        }
    }
}
