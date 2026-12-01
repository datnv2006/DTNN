package com.fis.notify.config;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import com.fis.logging.processor.mongo.MongoTtlIndexHelper;
import com.fis.notify.config.properties.NotifyProperties;
import com.fis.notify.document.NotifySendLog;

import lombok.extern.slf4j.Slf4j;

/**
 * Đặt TTL cho {@code notify_send_log} để Mongo tự xoá log gửi quá hạn.
 *
 * <p><b>Vì sao có ngay từ đầu, không để sau:</b> {@code http_exchange_log} lên tới 444.398
 * document (91MB dữ liệu + 77MB index) trước khi có ai nghĩ tới việc dọn. {@code notify_send_log}
 * sinh 1 document cho MỖI (người nhận × kênh) và mỗi document chứa nội dung đã render — nó sẽ to
 * nhanh hơn log HTTP. Thêm TTL sau khi collection đã lớn thì lần dọn đầu là một đợt xoá khổng lồ.
 *
 * <p>Cơ chế + 3 cái bẫy của TTL trên Mongo: đọc {@link MongoTtlIndexHelper}.
 *
 * <p>Chạy ở {@link ApplicationReadyEvent} và mọi lỗi chỉ ghi log: mất TTL còn đỡ hơn service không
 * khởi động được.
 *
 * @since 2026-09-10
 */
@Slf4j
@Component
public class NotifySendLogRetentionConfig {

    /** Index TTL PHẢI là index đơn field — không trùng tên với compound index nào của document. */
    private static final String TTL_FIELD = "createdAt";
    private static final String TTL_INDEX = "ix_send_ttl_created";

    private final NotifyProperties properties;
    private final MongoTtlIndexHelper ttlHelper;

    public NotifySendLogRetentionConfig(MongoTemplate mongoTemplate, NotifyProperties properties) {
        this.properties = properties;
        this.ttlHelper = new MongoTtlIndexHelper(mongoTemplate);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void applyRetention() {
        NotifyProperties.SendLog cfg = properties.getSendLog();
        if (!cfg.isRetentionEnabled()) {
            log.warn("TTL log gửi đang TẮT (notify.send-log.retention-enabled=false) — {} sẽ tăng vô hạn",
                    NotifySendLog.COLLECTION);
            return;
        }
        ttlHelper.ensureTtlIndex(NotifySendLog.COLLECTION, TTL_FIELD, TTL_INDEX, cfg.getRetention());
    }
}
