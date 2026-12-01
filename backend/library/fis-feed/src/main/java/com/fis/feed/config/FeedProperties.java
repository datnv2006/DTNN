package com.fis.feed.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Cấu hình {@code feed.*}. {@code enabled=false} (mặc định): không đăng ký listener Hibernate và
 * {@code FeedService.publish} không làm gì — preview / nạp lần đầu vẫn chạy được.
 *
 * <p>{@code allowedTables}, {@code columnDenyPattern}, {@code topicPrefix}, {@code allowedConnections} là các lan can
 * bảo mật (rà 02/11): chỉ đổi được bằng yml/biến môi trường của service, KHÔNG sửa được qua API/UI cấu hình.</p>
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "feed")
public class FeedProperties {

    public static final String FALLBACK_LOGGER = "feed-fallback";

    /** 16 bảng thường được phép làm nguồn {@code TABLE} (PL 4.6) — chốt hanx 02/11. */
    public static final List<String> DEFAULT_ALLOWED_TABLES = List.of("DOCUMENT_FILE", "DOC_REGISTER", "DOC_SIGNATURE",
            "DOC_TYPE", "EQUIPMENT_MAINTENANCE", "GOODS", "GOODS_ATTRIBUTE", "GOODS_CATEGORY", "INSPECTION_ORG",
            "PRESERVATION_LOG", "QUALITY_CRITERIA_ITEM", "STOCK_CARD", "STOCK_INVENTORY", "STOCK_MOVEMENT",
            "STOCK_SNAPSHOT", "WAREHOUSE");

    /** Cột bị chặn ở MỌI loại nguồn: không lưu được, không đọc, không liệt kê. Khớp trọn tên cột (HOA). */
    public static final String DEFAULT_COLUMN_DENY_PATTERN = ".*(CREDENTIAL|PASSWORD|PASSWD|SECRET|TOKEN|PRIVATE|SALT).*|.*_ENC";

    private boolean enabled = false;
    /** Ghi dấu vết (chỉ metadata, KHÔNG payload) của bản tin gửi lỗi vào appender {@code FEED_FALLBACK}. */
    private boolean fallbackFileEnabled = true;
    /** Trần kích thước bản tin (byte). Kafka DEV message.max.bytes ~1MB; chừa biên cho header/key. */
    private int maxMessageBytes = 900_000;
    /** Thời gian sống của cache cấu hình; hết hạn thì nạp lại (cách duy nhất để service KHÁC với service sửa cấu hình thấy thay đổi). */
    private long configCacheTtlSeconds = 60;
    /** Cache whitelist cột (USER_TAB_COLUMNS). */
    private long schemaCacheTtlSeconds = 300;
    /** Bảng được phép cho nguồn TABLE (HOA). Ngoài danh sách ⇒ 400 khi lưu, bỏ qua khi đọc. */
    private List<String> allowedTables = DEFAULT_ALLOWED_TABLES;
    private String columnDenyPattern = DEFAULT_COLUMN_DENY_PATTERN;
    /** Trần số khoá một điểm đẩy "theo truy vấn" được phép nạp sau commit; vượt ⇒ WARN + fallback "cần backfill" (N4). */
    private int maxResolvedKeys = 5000;
    /** Tiền tố bắt buộc của topic — chặn ghi vào topic nội bộ (dtnn.doc.cancelled, dtnn.audit.entity-change...). */
    private String topicPrefix = "dtnn.dwh.";
    /** Kết nối Kafka được phép — connection riêng cho Kho ({@code messaging.kafka.dwh}). */
    private List<String> allowedConnections = List.of("dwh");
    private final Executor executor = new Executor();

    @Getter
    @Setter
    public static class Executor {
        private int corePoolSize = 1;
        private int maxPoolSize = 2;
        /** Hàng đợi có trần; đầy ⇒ bỏ task + ghi fallback metadata (KHÔNG chạy trên luồng gọi). */
        private int queueCapacity = 2000;
        private String threadNamePrefix = "feed-";
    }
}
