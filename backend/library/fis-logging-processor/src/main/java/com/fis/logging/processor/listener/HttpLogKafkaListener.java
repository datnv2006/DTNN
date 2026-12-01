package com.fis.logging.processor.listener;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.logging.model.HttpLogMessage;
import com.fis.logging.processor.config.HttpLogKafkaConfig;
import com.fis.logging.processor.writer.HttpLogMongoWriter;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Nhận log HTTP từ Kafka rồi ghi DB. Đối xứng với {@code AuditEventKafkaListener} của luồng audit.
 *
 * <p>CHỈ bật ở <b>một</b> service (admin-service). Bật ở nhiều nơi thì Kafka chia partition, mỗi app
 * ghi một phần — không sai dữ liệu nhưng khó truy vết và mỗi app phải mở connection Mongo.
 *
 * <p>Ghi DB qua {@link HttpLogMongoWriter} (mapper + batch + executor + phân nhánh
 * SERVER/CLIENT đã có sẵn) — đây là đường ghi Mongo DUY NHẤT của log HTTP.
 *
 * @author system
 * @since 2026-08-11
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "logging.processor.kafka.consumer", name = "enabled", havingValue = "true")
public class HttpLogKafkaListener {

    private final ObjectMapper objectMapper;
    private final HttpLogMongoWriter httpLogMongoWriter;

    @KafkaListener(
            topics = "${logging.processor.kafka.topic:dtnn.log.http-exchange}",
            containerFactory = HttpLogKafkaConfig.LISTENER_CONTAINER_FACTORY)
    public void onMessage(String payload) {
        HttpLogMessage message = parse(payload);
        if (message == null) {
            return; // poison message: đã log, bỏ qua để không kẹt partition
        }

        // Lỗi Mongo CỐ Ý không bắt ở đây -> container retry theo error handler mặc định.
        httpLogMongoWriter.write(message);
    }

    private HttpLogMessage parse(String payload) {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(payload, HttpLogMessage.class);
        } catch (Exception ex) {
            // JSON hỏng thì retry bao nhiêu lần cũng hỏng -> log rồi bỏ, đừng để nghẽn partition
            log.error("Không parse được bản tin log HTTP, bỏ qua: {}", ex.getMessage());
            return null;
        }
    }
}
