package com.fis.audit.listener;

import com.fis.messaging.core.MessagingClientRegistry;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Đẩy bản tin audit bị CHẶN hoặc xử lý lỗi sang DLQ {@code dtnn.audit.entity-change.dlq}, giữ NGUYÊN
 * payload + key gốc, kèm header lý do để người vận hành đọc, sửa và phát lại (hanx chốt 16/10/2026:
 * chặn + DLQ thay vì ghi bừa).
 *
 * <p>Cùng khuôn {@code OutboundNotifyDeadLetterPublisher} của notify-service (cùng 5 header). Dùng
 * connection riêng ({@code messaging.kafka.auditdlq}, value serializer = String): connection
 * {@code audit} serialize value bằng JSON nên một chuỗi JSON hỏng sẽ bị bọc thêm dấu nháy, mất nguyên văn.</p>
 *
 * <p>Gửi ĐỒNG BỘ có timeout và <b>không ném</b>: DLQ hỏng không được làm nghẽn partition của topic
 * chính. Gửi không được thì ghi ERROR kèm cả payload (dấu vết cuối cùng) và trả {@code false}.</p>
 *
 * @since 16/10/2026
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "audit.consumer", name = "enabled", havingValue = "true")
public class AuditDeadLetterPublisher {

    public static final String HEADER_ERROR_REASON = "x-error-reason";
    public static final String HEADER_ORIGINAL_TOPIC = "x-original-topic";
    public static final String HEADER_ORIGINAL_PARTITION = "x-original-partition";
    public static final String HEADER_ORIGINAL_OFFSET = "x-original-offset";
    public static final String HEADER_FAILED_AT = "x-failed-at";

    static final String DEFAULT_DLQ_TOPIC = "dtnn.audit.entity-change.dlq";
    static final String DEFAULT_DLQ_CONNECTION = "auditdlq";
    private static final int MAX_REASON_LENGTH = 500;
    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final MessagingClientRegistry registry;
    private final String dlqTopic;
    private final String dlqConnection;

    public AuditDeadLetterPublisher(MessagingClientRegistry registry,
                                    @Value("${audit.consumer.dlq-topic:" + DEFAULT_DLQ_TOPIC + "}") String dlqTopic,
                                    @Value("${audit.consumer.dlq-connection:" + DEFAULT_DLQ_CONNECTION + "}")
                                    String dlqConnection) {
        this.registry = registry;
        this.dlqTopic = dlqTopic;
        this.dlqConnection = dlqConnection;
    }

    /**
     * @return {@code true} nếu DLQ đã nhận bản tin; {@code false} nếu gửi lỗi (đã ghi log, không ném)
     */
    public boolean publish(ConsumerRecord<String, String> original, String reason) {
        try {
            KafkaTemplate<String, Object> template = registry.kafka(dlqConnection);
            ProducerRecord<String, Object> dlqRecord =
                    new ProducerRecord<>(dlqTopic, null, original.key(), original.value());
            add(dlqRecord, HEADER_ERROR_REASON, truncate(reason));
            add(dlqRecord, HEADER_ORIGINAL_TOPIC, original.topic());
            add(dlqRecord, HEADER_ORIGINAL_PARTITION, String.valueOf(original.partition()));
            add(dlqRecord, HEADER_ORIGINAL_OFFSET, String.valueOf(original.offset()));
            add(dlqRecord, HEADER_FAILED_AT, OffsetDateTime.now(ZoneId.systemDefault()).toString());
            template.send(dlqRecord).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            log.warn("Đã chuyển bản tin audit sang DLQ {} (từ {}-{}@{}): {}", dlqTopic, original.topic(),
                    original.partition(), original.offset(), reason);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logLost(original, reason, e);
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            logLost(original, reason, e);
        }
        return false;
    }

    private void logLost(ConsumerRecord<String, String> original, String reason, Exception e) {
        log.error("KHÔNG gửi được sang DLQ {} — bản tin audit bị bỏ (từ {}-{}@{}, lý do gốc: {}, lỗi DLQ: {}) payload={}",
                dlqTopic, original.topic(), original.partition(), original.offset(), reason, e.toString(),
                original.value());
    }

    private static void add(ProducerRecord<String, Object> dlqRecord, String name, String value) {
        dlqRecord.headers().add(name, (value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
    }

    private static String truncate(String reason) {
        String r = reason == null ? "unknown" : reason;
        return r.length() <= MAX_REASON_LENGTH ? r : r.substring(0, MAX_REASON_LENGTH);
    }
}
