package com.fis.logging.processor.sink;

import com.fis.logging.model.HttpLogMessage;
import com.fis.logging.model.LogEvent;
import com.fis.logging.processor.entity.AccessLog;
import com.fis.logging.processor.repository.AccessLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Sink ghi <b>vết truy cập nhẹ</b> ({@code access_log}) cho mỗi lần gọi API.
 *
 * <p>Tận dụng event-bus HTTP sẵn có: với mỗi {@link HttpLogMessage} pha RESPONSE & origin SERVER,
 * map ra một {@link AccessLog} gọn rồi lưu MongoDB. Chạy trên thread tiêu thụ của bus (không chặn request).</p>
 *
 * <p>Khác với {@link HttpLogMongoWriter} (lưu log API chi tiết {@code http_server_exchange_log}).</p>
 *
 * @since 30/06/2026
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "logging.processor.access-log", name = "enabled", havingValue = "true")
public class AccessLogSink implements HttpLogSink {

    private final AccessLogRepository accessLogRepository;

    @Override
    public void handle(HttpLogMessage message) {
        if (message == null || message.getPayload() == null) {
            return;
        }
        if (message.getPhase() != HttpLogMessage.Phase.RESPONSE) {
            return;
        }
        LogEvent event = message.getPayload();
        if (event.getOrigin() != LogEvent.Origin.SERVER) {
            return; // access_log chỉ ghi truy cập API vào hệ thống (inbound)
        }
        try {
            accessLogRepository.save(toAccessLog(event));
        } catch (Exception ex) {
            log.warn("Cannot persist access_log for {}: {}", event.getCorrelationId(), ex.getMessage());
        }
    }

    private AccessLog toAccessLog(LogEvent event) {
        return AccessLog.builder()
                .url(buildUrl(event))
                .appName(event.getAppName())
                .ip(event.getRemoteAddr())
                .userId(event.getUsername())
                .accessTime(toLocalDateTime(event.getStartedAt()))
                .build();
    }

    private String buildUrl(LogEvent event) {
        String path = event.getPath() == null ? "" : event.getPath();
        String query = event.getQuery();
        return (query == null || query.isBlank()) ? path : path + "?" + query;
    }

    private LocalDateTime toLocalDateTime(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
    }
}
