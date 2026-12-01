package com.fis.integration.reliability;

import com.fis.integration.config.properties.IntegrationProperties;
import com.fis.messaging.core.MessagePublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Đẩy thông tin lời gọi lỗi vào dead-letter (Kafka/Rabbit) qua {@link MessagePublisher}.
 * Fail-safe: thiếu messaging hoặc lỗi khi publish sẽ chỉ log, không che lỗi gốc.
 *
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeadLetterPublisher {

    private final ObjectProvider<MessagePublisher> messagePublisherProvider;
    private final IntegrationProperties properties;

    public void publish(String endpointCode, Object input, Throwable error) {
        IntegrationProperties.DeadLetter dl = properties.getDeadletter();
        if (!dl.isEnabled()) {
            return;
        }
        MessagePublisher publisher = messagePublisherProvider.getIfAvailable();
        if (publisher == null) {
            log.warn("DLQ bật nhưng không có MessagePublisher — bỏ qua endpoint={}", endpointCode);
            return;
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("endpointCode", endpointCode);
        payload.put("input", input);
        payload.put("error", error == null ? null : error.getMessage());
        payload.put("timestamp", Instant.now().toString());

        try {
            if ("RABBIT".equalsIgnoreCase(dl.getEngine())) {
                publisher.publishToRabbit(dl.getDestination(), endpointCode, payload, null);
            } else {
                publisher.publishToKafka(dl.getDestination(), endpointCode, payload, null);
            }
            log.info("Đã đẩy lời gọi lỗi vào DLQ '{}' (endpoint={})", dl.getDestination(), endpointCode);
        } catch (Exception ex) {
            log.error("Đẩy DLQ thất bại (endpoint={}): {}", endpointCode, ex.getMessage());
        }
    }
}
