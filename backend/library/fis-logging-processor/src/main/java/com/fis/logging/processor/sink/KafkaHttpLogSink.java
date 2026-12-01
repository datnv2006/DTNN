package com.fis.logging.processor.sink;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.logging.model.HttpLogMessage;
import com.fis.logging.model.LogEvent;
import com.fis.logging.processor.config.properties.LoggingProcessorProperties;
import com.fis.messaging.core.MessagePublisher;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Đẩy log HTTP lên Kafka thay vì tự ghi Mongo. Cùng cơ chế với audit log: producer chỉ publish,
 * một consumer duy nhất ({@code admin-service}) ghi DB.
 *
 * <p>Vị trí trong luồng — vẫn nằm SAU hop async của {@code SpringLogEventBus} nên việc publish
 * chạy trên thread của bus, KHÔNG chặn request nghiệp vụ:
 *
 * <pre>
 * Logbook (thread request) -> FailSafeSink -> ExternalLogbookSink
 *      -> logEventBus.publish()   [queue.offer, non-blocking]
 *          | thread bus
 *        HttpLogMessageListener -> KafkaHttpLogSink -> Kafka
 * </pre>
 *
 * <p>Publish lỗi thì KHÔNG ném ra ngoài — {@code HttpLogMessageListener} đã bắt exception của
 * từng sink, nhưng bắt tại đây để log gọn và có đường fallback ra file.
 *
 * @author system
 * @since 2026-08-11
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "logging.processor.kafka", name = "enabled", havingValue = "true")
public class KafkaHttpLogSink implements HttpLogSink {

    /** Logger riêng để tách JSON fallback khỏi log ứng dụng (xem logback.xml của audit-fallback). */
    private static final Logger FALLBACK = LoggerFactory.getLogger("http-log-fallback");

    private final LoggingProcessorProperties properties;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<MessagePublisher> messagePublisherProvider;

    @Override
    public void handle(HttpLogMessage message) {
        if (message == null || message.getPayload() == null) {
            return;
        }

        // Bỏ REQUEST phase — giống DbHttpLogSink: pha này chỉ để trace realtime, thông tin còn
        // thiếu (status/duration/responseBody). Chỉ publish event hoàn chỉnh ở RESPONSE
        // => đúng 1 bản tin cho 1 lượt gọi.
        if (message.getPhase() == HttpLogMessage.Phase.REQUEST) {
            return;
        }

        MessagePublisher publisher = messagePublisherProvider.getIfAvailable();
        if (publisher == null) {
            log.warn("Không có MessagePublisher — bỏ log HTTP correlationId={}", message.getCorrelationId());
            writeFallback(message);
            return;
        }

        LoggingProcessorProperties.Kafka cfg = properties.getKafka();
        try {
            // headers = null có chủ ý: nhánh có headers của DefaultMessagePublisher dùng
            // executeInTransaction() -> đòi producer có transactional.id. Mọi thông tin đã nằm trong payload.
            publisher.publishToKafka(cfg.getConnection(), cfg.getTopic(), partitionKey(message), message, null);
        } catch (Exception ex) {
            log.warn("Publish log HTTP correlationId={} lên topic {} thất bại: {}",
                    message.getCorrelationId(), cfg.getTopic(), ex.getMessage());
            writeFallback(message);
        }
    }

    /**
     * Khóa partition = {@code requestId} để MỌI lượt gọi phát sinh trong cùng một request nghiệp vụ
     * (inbound + các outbound nó gọi ra) về cùng partition, đọc log theo request không bị tán ra
     * nhiều partition. Thiếu {@code requestId} thì lùi về {@code correlationId} của Logbook.
     */
    private String partitionKey(HttpLogMessage message) {
        LogEvent event = message.getPayload();
        String requestId = event == null ? null : event.getRequestId();
        if (requestId != null && !requestId.isBlank()) {
            return requestId;
        }
        return message.getCorrelationId();
    }

    /** Ghi JSON bản tin ra logger fallback để nạp tay lại sau. Mặc định TẮT (payload có cả body). */
    private void writeFallback(HttpLogMessage message) {
        if (!properties.getKafka().isFallbackFileEnabled()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(message);
            FALLBACK.error(json);
        } catch (Exception ex) {
            // hết đường cứu: chỉ log, tuyệt đối không ném ngược ra luồng gọi
            log.error("Không serialize được log HTTP correlationId={} để ghi fallback: {}",
                    message.getCorrelationId(), ex.getMessage());
        }
    }
}
