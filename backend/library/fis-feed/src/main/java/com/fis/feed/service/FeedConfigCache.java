package com.fis.feed.service;

import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedFieldDef;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Cache cấu hình feed ở bộ nhớ cục bộ, hết hạn theo TTL ({@code feed.config-cache-ttl-seconds}) và xoá được bằng
 * {@link #refresh()} (API {@code /feed-config/refresh-cache}). TTL là cách duy nhất để service KHÁC với service sửa
 * cấu hình thấy thay đổi.
 *
 * <p>Đọc bằng {@link JdbcTemplate} (không dùng JPA repository): hàm này được listener Hibernate gọi GIỮA transaction
 * nghiệp vụ — truy vấn JPA ở đó kích hoạt flush lồng nhau, còn method {@code @Transactional} lỗi SQL sẽ đánh dấu
 * rollback-only làm chết giao dịch nghiệp vụ (bài học AuditToggleService). Bảng chưa tạo/lỗi DB ⇒ log WARN, coi như
 * chưa có cấu hình nào và thử lại sau {@value #RETRY_AFTER_FAILURE_MS} ms.</p>
 */
@Slf4j
@Component
public class FeedConfigCache {

    static final long RETRY_AFTER_FAILURE_MS = 30_000;

    private static final String CONFIG_SELECT_SQL = """
            SELECT c.FEED_CONFIG_ID, c.SOURCE_KIND, c.SOURCE_REF, c.FILTER_COLUMN, c.FILTER_VALUES,
             c.TARGET_TABLE, c.SOURCE_CODE, c.SCHEMA_VERSION, c.CONNECTION_NAME, c.TOPIC, c.STATUS, c.KEY_STYLE
             FROM FEED_CONFIG c\s""";
    private static final String CONFIG_ORDER_SQL = " ORDER BY c.FEED_CONFIG_ID";
    private static final String CONFIG_BY_ID_SQL = CONFIG_SELECT_SQL + "WHERE c.FEED_CONFIG_ID = ?" + CONFIG_ORDER_SQL;
    private static final String ACTIVE_CONFIGS_SQL = CONFIG_SELECT_SQL + "WHERE c.STATUS = 1" + CONFIG_ORDER_SQL;

    private record Snapshot(List<FeedDefinition> active, Map<Long, String> reportCodes, long expiresAtMs) {
    }

    private final JdbcTemplate jdbc;
    private final long ttlMs;
    private final FeedProperties properties;
    private final AtomicReference<Snapshot> snapshot = new AtomicReference<>();

    public FeedConfigCache(JdbcTemplate jdbc, FeedProperties properties) {
        this.jdbc = jdbc;
        this.ttlMs = properties.getConfigCacheTtlSeconds() * 1000L;
        this.properties = properties;
    }

    /** Cấu hình đang bật (STATUS=1) của một loại nguồn. */
    public List<FeedDefinition> forKind(String kind) {
        return current().active().stream().filter(d -> d.sourceKind().equals(kind)).toList();
    }

    public boolean hasKind(String kind) {
        return current().active().stream().anyMatch(d -> d.sourceKind().equals(kind));
    }

    /** Có cấu hình TABLE cho bảng này không (tên bảng so không phân biệt hoa thường). */
    public boolean hasTable(String table) {
        return current().active().stream()
                .anyMatch(d -> "TABLE".equals(d.sourceKind()) && d.sourceRef().equalsIgnoreCase(table));
    }

    /** Nạp một cấu hình theo id, KỂ CẢ đang tắt (preview / nạp lần đầu), không qua cache. */
    public Optional<FeedDefinition> load(Long id) {
        return loadAll(CONFIG_BY_ID_SQL, id).stream().findFirst();
    }

    /** Mã báo cáo theo REPORT_CONFIG_ID — chỉ các báo cáo CÓ cấu hình feed, nạp cùng snapshot (không SQL mỗi thay đổi, N5). */
    public Optional<String> reportCodeById(Long id) {
        return Optional.ofNullable(current().reportCodes().get(id));
    }

    private Map<Long, String> loadReportCodes() {
        try {
            Map<Long, String> codes = new HashMap<>();
            jdbc.query("SELECT REPORT_CONFIG_ID, CODE FROM REPORT_CONFIG WHERE CODE IN"
                    + " (SELECT SOURCE_REF FROM FEED_CONFIG WHERE SOURCE_KIND = 'REPORT' AND STATUS = 1)",
                    (RowCallbackHandler) rs -> codes.put(rs.getLong(1), rs.getString(2)));
            return Map.copyOf(codes);
        } catch (RuntimeException ex) {
            log.warn("Feed: không nạp được mã REPORT_CONFIG: {}", ex.getMessage());
            return Map.of();
        }
    }

    public void refresh() {
        snapshot.set(null);
    }

    private Snapshot current() {
        Snapshot s = snapshot.get();
        long now = System.currentTimeMillis();
        if (s != null && now < s.expiresAtMs()) {
            return s;
        }
        Snapshot fresh;
        try {
            fresh = new Snapshot(loadAll(ACTIVE_CONFIGS_SQL).stream().filter(this::readable).toList(), loadReportCodes(),
                    now + ttlMs);
        } catch (RuntimeException ex) {
            log.warn("Không nạp được cấu hình feed (bảng FEED_CONFIG/FEED_FIELD đã tạo chưa?): {} — tạm coi như chưa có cấu hình",
                    ex.getMessage());
            fresh = new Snapshot(List.of(), Map.of(), now + RETRY_AFTER_FAILURE_MS);
        }
        snapshot.set(fresh);
        return fresh;
    }

    /**
     * Cấu hình bị bỏ qua khi đọc (S1/S2): TABLE ngoài {@code feed.allowed-tables}. FEED_CONFIG sửa SQL tay được nên
     * không tin dữ liệu — kiểm lại ở đây chứ không chỉ ở API.
     */
    private boolean readable(FeedDefinition d) {
        if ("TABLE".equals(d.sourceKind()) && properties.getAllowedTables().stream()
                .noneMatch(t -> t.equalsIgnoreCase(d.sourceRef()))) {
            log.warn("Feed {} ({}): bảng {} không nằm trong feed.allowed-tables — bỏ qua", d.id(), d.targetTable(), d.sourceRef());
            return false;
        }
        return true;
    }

    private List<FeedDefinition> loadAll(String sql, Object... args) {
        Map<Long, List<FeedFieldDef>> fields = new HashMap<>();
        jdbc.query("SELECT FEED_CONFIG_ID, FEED_FIELD_ID, GRID_KEY, SOURCE_REF, TARGET_NAME, TARGET_SLOT, SORT_ORDER"
                        + " FROM FEED_FIELD ORDER BY FEED_CONFIG_ID, SORT_ORDER, FEED_FIELD_ID",
                rs -> {
                    // SORT_ORDER là NUMBER(4): Oracle trả BigDecimal ⇒ không ép (Integer) getObject (đo DEV 02/11)
                    int sortOrder = rs.getInt(7);
                    Integer sort = rs.wasNull() ? null : sortOrder;
                    fields.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(new FeedFieldDef(
                            rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6),
                            sort));
                });
        return jdbc.query(sql,
                (rs, i) -> new FeedDefinition(rs.getLong(1), rs.getString(2).toUpperCase(Locale.ROOT), rs.getString(3),
                        rs.getString(4), FeedDefinition.splitValues(rs.getString(5)), rs.getString(6), rs.getString(7),
                        rs.getString(8), rs.getString(9), rs.getString(10), rs.getInt(11) == 1,
                        List.copyOf(fields.getOrDefault(rs.getLong(1), List.of())), rs.getString(12)),
                args);
    }
}
