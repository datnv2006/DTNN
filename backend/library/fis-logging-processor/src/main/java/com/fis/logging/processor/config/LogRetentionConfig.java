package com.fis.logging.processor.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import com.fis.logging.processor.config.properties.LoggingProcessorProperties;
import com.fis.logging.processor.mongo.MongoTtlIndexHelper;

import lombok.extern.slf4j.Slf4j;

/**
 * Tạo index TTL để MongoDB tự xoá log quá hạn.
 *
 * <h2>Vì sao cần</h2>
 * <p>Trước 2026-09-09 KHÔNG có gì dọn 2 collection này. Đo thật trên DEV:
 * {@code http_exchange_log} 444.398 document — 91MB dữ liệu + 77MB index — và tăng ~27k
 * document/ngày; {@code access_log} 95.333 document. Không ai xoá thì nó chỉ có một hướng là to
 * lên, và mỗi document lại chứa cả header (có {@code Authorization}) lẫn body nghiệp vụ.
 *
 * <p>Phần cơ chế (3 cái bẫy của TTL trên Mongo) nằm ở {@link MongoTtlIndexHelper} — đọc javadoc
 * lớp đó trước khi đổi bất cứ gì liên quan đến index.
 *
 * <h2>Chạy ở đâu</h2>
 * <p>Chỉ ở service ĐANG GHI Mongo — cùng cờ với consumer
 * ({@code logging.processor.kafka.consumer.enabled}). Không tách cờ riêng vì service không ghi
 * collection này thì cũng không có lý do đổi index của nó.
 *
 * <p>Chạy ở {@link ApplicationReadyEvent} chứ không phải {@code @PostConstruct}: cần Mongo đã sẵn
 * sàng, và index lỗi thì KHÔNG được làm service không khởi động được — log HTTP mất TTL còn đỡ hơn
 * cả service chết.
 *
 * <h2>Cố ý KHÔNG áp cho audit log</h2>
 * <p>{@code audit_log} / {@code table_log} / {@code column_log} là <b>vết nghiệp vụ</b>, thời hạn
 * lưu là quyết định của nghiệp vụ/pháp lý chứ không phải mặc định kỹ thuật. Hiện chúng cũng chỉ
 * 39 document. Muốn đặt hạn cho chúng thì phải có người chốt con số trước.
 *
 * @author system
 * @since 2026-09-09
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "logging.processor.kafka.consumer", name = "enabled", havingValue = "true")
public class LogRetentionConfig {

    private static final String HTTP_LOG_COLLECTION = "http_exchange_log";
    private static final String HTTP_LOG_TTL_FIELD = "startedAt";
    private static final String HTTP_LOG_TTL_INDEX = "ix_http_ttl_started";

    private static final String ACCESS_LOG_COLLECTION = "access_log";
    private static final String ACCESS_LOG_TTL_FIELD = "accessTime";
    private static final String ACCESS_LOG_TTL_INDEX = "ix_access_ttl_time";

    private final LoggingProcessorProperties properties;
    private final MongoTtlIndexHelper ttlHelper;

    public LogRetentionConfig(MongoTemplate mongoTemplate, LoggingProcessorProperties properties) {
        this.properties = properties;
        this.ttlHelper = new MongoTtlIndexHelper(mongoTemplate);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void applyRetention() {
        LoggingProcessorProperties.Retention retention = properties.getRetention();
        if (!retention.isEnabled()) {
            log.warn("TTL log đang TẮT (logging.processor.retention.enabled=false) — 2 collection log sẽ tăng vô hạn");
            return;
        }
        ttlHelper.ensureTtlIndex(HTTP_LOG_COLLECTION, HTTP_LOG_TTL_FIELD, HTTP_LOG_TTL_INDEX,
                retention.getHttpExchangeLog());
        ttlHelper.ensureTtlIndex(ACCESS_LOG_COLLECTION, ACCESS_LOG_TTL_FIELD, ACCESS_LOG_TTL_INDEX,
                retention.getAccessLog());
    }
}
