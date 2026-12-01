package com.fis.feed.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedChange;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedKeys;
import com.fis.messaging.core.MessagePublisher;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Đẩy một bản tin feed sang Kafka. Khoá = {@code ma_nguon#bang#khoa_nguon}; {@code headers = null} BẮT BUỘC (nhánh có
 * headers của DefaultMessagePublisher dùng {@code executeInTransaction} đòi producer có transactional.id).
 *
 * <p><b>Không bao giờ ném.</b> Gửi lỗi, thiếu {@link MessagePublisher}, bản tin quá cỡ ({@code feed.max-message-bytes};
 * Kafka DEV ~1MB), hoặc hàng đợi đầy ⇒ ghi 1 dòng JSON vào logger {@code feed-fallback} (appender {@code FEED_FALLBACK}) +
 * log WARN. <b>Dòng fallback CHỈ chứa metadata</b> ({@code bang, khoa_nguon, topic, connection, key, bytes, reason}),
 * KHÔNG chứa payload (rà bảo mật S4/D2: dữ liệu nghiệp vụ không được nằm trên đĩa/log); khôi phục bằng nạp lại theo
 * khoá ({@code FeedBackfillThread}).</p>
 *
 * <p>Lan can S2: topic phải có tiền tố {@code feed.topic-prefix} và connection phải thuộc
 * {@code feed.allowed-connections} — kiểm lại ở đây vì FEED_CONFIG sửa SQL tay được; sai thì KHÔNG gửi.</p>
 */
@Slf4j
@Component
public class FeedPublisher {

    private static final Logger FALLBACK = LoggerFactory.getLogger(FeedProperties.FALLBACK_LOGGER);
    private static final String FIELD_REASON = "reason";

    private final ObjectProvider<MessagePublisher> messagePublisher;
    private final ObjectMapper objectMapper;
    private final FeedProperties properties;

    public FeedPublisher(ObjectProvider<MessagePublisher> messagePublisher, ObjectMapper objectMapper,
                         FeedProperties properties) {
        this.messagePublisher = messagePublisher;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    /** {@code ma_nguon#bang#khoa_nguon} — {@code key} là khoá THÔ, được tách không gian theo {@link FeedKeys}. */
    public static String kafkaKey(FeedDefinition def, String key) {
        return def.sourceCode() + "#" + def.targetTable() + "#" + FeedKeys.sourceKey(def, key);
    }

    /** @return true nếu đã giao cho Kafka producer; false nếu không gửi (đã log / ghi fallback metadata). */
    public boolean publish(FeedDefinition def, String key, Map<String, Object> payload) {
        if (!def.topic().startsWith(properties.getTopicPrefix())
                || !properties.getAllowedConnections().contains(def.connectionName())) {
            log.warn("Feed {} khoá {}: topic '{}' / connection '{}' không hợp lệ (cần tiền tố '{}' và connection {}) — KHÔNG gửi",
                    def.targetTable(), key, def.topic(), def.connectionName(), properties.getTopicPrefix(),
                    properties.getAllowedConnections());
            fallback(def, key, 0, "topic-or-connection-not-allowed");
            return false;
        }
        String json;
        Object tree;
        try {
            tree = FeedRecordBuilder.toTree(payload);
            json = objectMapper.writeValueAsString(tree);
        } catch (Exception ex) {
            log.warn("Feed {} khoá {}: không serialize được bản tin: {}", def.targetTable(), key, ex.getMessage());
            fallback(def, key, 0, "serialize-failed");
            return false;
        }
        int bytes = json.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > properties.getMaxMessageBytes()) {
            log.warn("Feed {} khoá {}: bản tin {} byte vượt trần {} — không gửi, ghi FEED_FALLBACK (metadata)",
                    def.targetTable(), key, bytes, properties.getMaxMessageBytes());
            fallback(def, key, bytes, "too-large");
            return false;
        }
        MessagePublisher publisher = messagePublisher.getIfAvailable();
        if (publisher == null) {
            log.warn("Feed {} khoá {}: không có MessagePublisher — ghi FEED_FALLBACK", def.targetTable(), key);
            fallback(def, key, bytes, "no-publisher");
            return false;
        }
        try {
            // Payload là Map để JsonSerializer của connection tự ghi JSON (chuỗi JSON sẽ bị bọc thêm dấu nháy)
            // Gửi cây JSON (không phải Map): mapper ứng dụng NON_NULL sẽ bỏ trường null của Map
            publisher.publishToKafka(def.connectionName(), def.topic(), kafkaKey(def, key), tree, null);
            return true;
        } catch (Exception ex) {
            log.warn("Feed {} khoá {}: gửi topic {} lỗi: {} — ghi FEED_FALLBACK", def.targetTable(), key, def.topic(),
                    ex.getMessage());
            fallback(def, key, bytes, "send-failed");
            return false;
        }
    }

    /**
     * Hàng đợi feed đầy ⇒ task bị bỏ: ghi khoá bị bỏ để nạp lại bằng backfill (chỉ kind/ref/khoá, KHÔNG payload).
     */
    public void fallbackDropped(Collection<FeedChange> changes) {
        if (!properties.isFallbackFileEnabled()) {
            return;
        }
        for (FeedChange c : changes) {
            Map<String, Object> line = new LinkedHashMap<>();
            line.put(FIELD_REASON, "queue-full");
            line.put("kind", c.kind());
            line.put("ref", c.ref());
            line.put("khoa_nguon", c.key());
            line.put("da_xoa", c.deleted());
            write(line);
        }
    }

    /**
     * Phần bị cắt/không xếp hàng/không tra được khoá của một bảng ⇒ ghi dấu "cần backfill bảng này" (chỉ metadata).
     * {@code reason}: {@code truncated} (vượt trần khoá), {@code queue-full}, {@code resolve-failed}.
     */
    public void fallbackNeedsBackfill(String table, String reason, int limit) {
        if (!properties.isFallbackFileEnabled()) {
            return;
        }
        Map<String, Object> line = new LinkedHashMap<>();
        line.put(FIELD_REASON, reason);
        line.put("kind", "TABLE");
        line.put("ref", table);
        line.put("limit", limit);
        line.put("action", "backfill");
        write(line);
    }

    private void fallback(FeedDefinition def, String key, int bytes, String reason) {
        if (!properties.isFallbackFileEnabled()) {
            return;
        }
        Map<String, Object> line = new LinkedHashMap<>();
        line.put(FIELD_REASON, reason);
        line.put("bang", def.targetTable());
        line.put("khoa_nguon", FeedKeys.sourceKey(def, key));
        line.put("topic", def.topic());
        line.put("connection", def.connectionName());
        line.put("key", kafkaKey(def, key));
        line.put("bytes", bytes);
        write(line);
    }

    private void write(Map<String, Object> line) {
        try {
            if (FALLBACK.isErrorEnabled()) {
                FALLBACK.error(objectMapper.writeValueAsString(line));
            }
        } catch (Exception ex) {
            log.error("Không ghi được FEED_FALLBACK (mất dấu vết): {}", ex.getMessage());
        }
    }
}
