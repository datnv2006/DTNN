package com.fis.logging.processor.model.mapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.stereotype.Component;

import com.fis.common.util.JsonUtils;
import com.fis.logging.model.LogEvent;
import com.fis.logging.processor.entity.HttpExchangeLog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Chuyển {@link LogEvent} thành entity lưu Mongo.
 *
 * <p><b>Gộp 2026-08-11</b>: trước có 2 method {@code toServerEntity}/{@code toClientEntity} map lại
 * cùng 21 field cho 2 entity gần y hệt. Nay 1 method, chiều gọi nằm ở
 * {@link HttpExchangeLog#getOrigin()}.
 *
 * @author Phuc Vu Minh
 * @since 18/11/2025
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LogEventMapper {

    /**
     * Map 1 {@link LogEvent} (cả 2 chiều) sang {@link HttpExchangeLog}.
     *
     * <p>{@code _id} TẤT ĐỊNH = {@code correlationId} của Logbook (duy nhất theo TỪNG LƯỢT GỌI).
     * Nhờ vậy {@code save()} thành upsert: Kafka giao lại bản tin (at-least-once) chỉ ghi đè đúng
     * document đó, không sinh bản trùng. Trước đây để null nên Mongo tự sinh {@code ObjectId} —
     * mỗi lần giao lại là thêm 1 document, không có gì phát hiện được.
     *
     * <p>KHÔNG dùng {@code requestId} làm {@code _id}: 1 {@code requestId} gồm 1 lượt inbound + N
     * lượt outbound của cùng request (kiểm dữ liệu thật: 29/29 requestId của chiều CLIENT cũng có ở
     * chiều SERVER). Lấy nó làm khóa thì request gọi ra 2 nơi sẽ mất 1 dòng log.
     *
     * <p>3 field chỉ có nghĩa ở một chiều — {@code remoteAddr} (SERVER), {@code targetService} và
     * {@code error} (CLIENT) — để null ở chiều kia; Mongo không lưu field null nên không tốn chỗ.
     *
     * @param event log event payload
     * @return entity đã map
     */
    public HttpExchangeLog toEntity(LogEvent event) {
        return HttpExchangeLog.builder()
                .id(event.getCorrelationId())
                .origin(event.getOrigin() == null ? null : event.getOrigin().name())
                .requestId(event.getRequestId())
                .appName(event.getAppName())
                .hostName(event.getHostName())
                .hostIp(event.getHostIp())
                .username(event.getUsername())
                .tenantId(event.getTenantId())
                .startedAt(toLocalDateTime(event.getStartedAt()))
                .endedAt(toLocalDateTime(event.getEndedAt()))
                .durationMs(event.getDurationMs())
                .remoteAddr(event.getRemoteAddr())
                .method(event.getMethod())
                .scheme(event.getScheme())
                .host(event.getHost())
                .port(event.getPort())
                .path(event.getPath())
                .query(event.getQuery())
                .targetService(event.getTargetService())
                .status(event.getStatus())
                .requestHeaders(JsonUtils.toJson(event.getRequestHeaders()))
                .responseHeaders(JsonUtils.toJson(event.getResponseHeaders()))
                .requestBody(event.getRequestBody())
                .responseBody(event.getResponseBody())
                .error(event.getError())
                .build();
    }

    // region Internals

    private LocalDateTime toLocalDateTime(Instant instant) {
        if (instant == null) {
            return null;
        }
        return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
    }

    // endregion
}
