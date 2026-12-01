package com.fis.feed.schema;

import com.fis.feed.config.FeedProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link ColumnCatalog} đọc {@code USER_TAB_COLUMNS} / {@code USER_CONSTRAINTS} (schema của chính kết nối).
 * Tên bảng luôn là tham số bind. Chỉ cache kết quả KHÁC rỗng — bảng chưa tạo thì lần sau hỏi lại.
 */
@Component
public class OracleColumnCatalog implements ColumnCatalog {

    private record Entry<T>(T value, long loadedAtMs) {
    }

    private final JdbcTemplate jdbc;
    private final long ttlMs;
    private final Map<String, Entry<Map<String, String>>> columnCache = new ConcurrentHashMap<>();
    private final Map<String, Entry<Optional<String>>> pkCache = new ConcurrentHashMap<>();

    public OracleColumnCatalog(JdbcTemplate jdbc, FeedProperties properties) {
        this.jdbc = jdbc;
        this.ttlMs = properties.getSchemaCacheTtlSeconds() * 1000L;
    }

    @Override
    public Map<String, String> columns(String table) {
        Entry<Map<String, String>> hit = columnCache.get(table);
        if (hit != null && System.currentTimeMillis() - hit.loadedAtMs() < ttlMs) {
            return hit.value();
        }
        Map<String, String> cols = new LinkedHashMap<>();
        jdbc.query("SELECT COLUMN_NAME, DATA_TYPE FROM USER_TAB_COLUMNS WHERE TABLE_NAME = ? ORDER BY COLUMN_ID",
                (RowCallbackHandler) rs -> cols.put(rs.getString(1), rs.getString(2)), table);
        // Giữ thứ tự COLUMN_ID cho source-fields (Map.copyOf làm xáo thứ tự cột trên màn cấu hình)
        Map<String, String> result = java.util.Collections.unmodifiableMap(cols);
        if (!result.isEmpty()) {
            columnCache.put(table, new Entry<>(result, System.currentTimeMillis()));
        }
        return result;
    }

    @Override
    public Optional<String> primaryKey(String table) {
        Entry<Optional<String>> hit = pkCache.get(table);
        if (hit != null && System.currentTimeMillis() - hit.loadedAtMs() < ttlMs) {
            return hit.value();
        }
        List<String> pk = new ArrayList<>(jdbc.queryForList(
                "SELECT cc.COLUMN_NAME FROM USER_CONSTRAINTS c JOIN USER_CONS_COLUMNS cc"
                        + " ON cc.CONSTRAINT_NAME = c.CONSTRAINT_NAME"
                        + " WHERE c.TABLE_NAME = ? AND c.CONSTRAINT_TYPE = 'P' ORDER BY cc.POSITION",
                String.class, table));
        Optional<String> result = pk.size() == 1 ? Optional.of(pk.getFirst()) : Optional.empty();
        if (result.isPresent()) {
            pkCache.put(table, new Entry<>(result, System.currentTimeMillis()));
        }
        return result;
    }

    @Override
    public void refresh() {
        columnCache.clear();
        pkCache.clear();
    }
}
