package com.fis.audit.config;

import com.fis.audit.config.properties.AuditProperties;
import com.fis.audit.document.TableLog;
import com.fis.audit.service.AuditClientAppRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Hai việc một lần lúc service CONSUMER (log-service) khởi động, cùng phục vụ trường {@code appCode}
 * thêm ngày 16/10/2026:
 * <ol>
 *   <li><b>Gán mã nội bộ cho {@code table_log} cũ</b> chưa có {@code appCode} — mọi vết trước ngày đó
 *       đều do service DTNN phát. Lọc theo "chưa có trường" nên chạy lại vô hại, môi trường nào cũng tự
 *       khớp mà không cần script tay.</li>
 *   <li><b>Báo ERROR nếu mã nội bộ chưa khai / đang ngừng</b> trong {@code AUDIT_CLIENT_APP} — khi đó
 *       TOÀN BỘ vết của các service DTNN sẽ rơi vào DLQ. Chỉ báo, không tự ghi dòng vào Oracle.</li>
 * </ol>
 *
 * <p>Nuốt mọi lỗi có chủ ý: ném từ listener của {@link ApplicationReadyEvent} là sập cả service.</p>
 *
 * @since 16/10/2026
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "audit.consumer", name = "enabled", havingValue = "true")
public class AuditAppCodeBackfill {

    private final MongoTemplate mongoTemplate;
    private final AuditClientAppRegistry registry;
    private final String internalAppCode;

    public AuditAppCodeBackfill(MongoTemplate mongoTemplate,
                                AuditClientAppRegistry registry,
                                @Value("${audit.app-code:" + AuditProperties.DEFAULT_APP_CODE + "}")
                                String internalAppCode) {
        this.mongoTemplate = mongoTemplate;
        this.registry = registry;
        this.internalAppCode = AuditClientAppRegistry.normalize(internalAppCode);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        backfill();
        checkInternalApp();
    }

    void backfill() {
        try {
            long updated = mongoTemplate.updateMulti(
                    new Query(Criteria.where("appCode").exists(false)),
                    new Update().set("appCode", internalAppCode),
                    TableLog.class).getModifiedCount();
            if (updated > 0) {
                log.info("Đã gán appCode={} cho {} table_log cũ", internalAppCode, updated);
            }
        } catch (Exception ex) {
            log.warn("Không gán được appCode cho table_log cũ: {}", ex.getMessage());
        }
    }

    void checkInternalApp() {
        try {
            AuditClientAppRegistry.Verdict verdict = registry.check(internalAppCode);
            if (verdict != AuditClientAppRegistry.Verdict.ACTIVE) {
                log.error("Mã ứng dụng nội bộ {} {} trong AUDIT_CLIENT_APP — MỌI vết của service DTNN sẽ vào DLQ."
                        + " Chạy Document/database/migrate-261016-audit-client-app.sql hoặc thêm qua màn Ứng dụng ghi log",
                        internalAppCode, verdict == AuditClientAppRegistry.Verdict.UNKNOWN ? "CHƯA KHAI" : "ĐANG NGỪNG");
            }
        } catch (Exception ex) {
            log.error("Không đọc được AUDIT_CLIENT_APP (bảng đã tạo chưa?): {}", ex.getMessage());
        }
    }
}
