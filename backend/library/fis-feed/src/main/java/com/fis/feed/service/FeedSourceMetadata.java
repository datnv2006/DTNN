package com.fis.feed.service;

import com.fis.feed.model.FeedKeyQuery;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tra metadata của nguồn (chỉ đọc, mọi giá trị bind, tên bảng viết cứng): {@code DOC_FIELD_KEY}, lưới/trường của loại
 * chứng từ, báo cáo. Dùng chung cho reader (ép kiểu, phân loại nơi lưu), validator và API {@code source-fields}.
 */
@Component
public class FeedSourceMetadata {

    /** Một dòng {@code DOC_FIELD_KEY}. */
    public record FieldKeyMeta(String fieldKey, String label, String dataType, String storage, String linkType) {
        public boolean isCrossRef() {
            return "XREF".equals(storage) || (linkType != null && !linkType.isBlank());
        }
    }

    public record Item(String ref, String label) {
    }

    private static final String DOC_FIELDS_SQL_HEAD = """
            SELECT f.FIELD_KEY, COALESCE(f.LABEL, k.LABEL_VI) FROM DOC_TYPE_FIELD f
             JOIN DOC_TYPE t ON t.DOC_TYPE_ID = f.DOC_TYPE_ID
             LEFT JOIN DOC_FIELD_KEY k ON k.FIELD_KEY = f.FIELD_KEY
             WHERE t.DOC_TYPE_CODE = ? AND\s""";
    private static final String DOC_FIELDS_SQL_TAIL = """
            \s AND (f.STATUS IS NULL OR f.STATUS = 1)
             ORDER BY f.SORT_ORDER, f.DOC_TYPE_FIELD_ID""";
    private static final String DOC_FIELDS_HEADER_SQL = DOC_FIELDS_SQL_HEAD + "f.GRID_KEY IS NULL" + DOC_FIELDS_SQL_TAIL;
    private static final String DOC_FIELDS_GRID_SQL = DOC_FIELDS_SQL_HEAD + "f.GRID_KEY = ?" + DOC_FIELDS_SQL_TAIL;

    private final NamedParameterJdbcTemplate named;
    private final JdbcTemplate jdbc;

    public FeedSourceMetadata(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    public Map<String, FieldKeyMeta> fieldKeys(Collection<String> keys) {
        Map<String, FieldKeyMeta> map = new HashMap<>();
        if (keys == null || keys.isEmpty()) {
            return map;
        }
        named.query("SELECT FIELD_KEY, LABEL_VI, DATA_TYPE, STORAGE, LINK_TYPE FROM DOC_FIELD_KEY WHERE FIELD_KEY IN (:keys)",
                new MapSqlParameterSource("keys", List.copyOf(keys)),
                (RowCallbackHandler) rs -> map.put(rs.getString(1), new FieldKeyMeta(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getString(5))));
        return map;
    }

    public boolean docTypeExists(String code) {
        return count("SELECT COUNT(*) FROM DOC_TYPE WHERE DOC_TYPE_CODE = ?", code) > 0;
    }

    /**
     * Chạy câu khoá ĐĂNG KÝ SẴN ({@link FeedKeyQuery}, SQL là hằng của enum), tham số bind, tối đa {@code limit} dòng.
     * Không nhận chuỗi SQL. Chạy SAU commit trên executor feed (C2).
     */
    public List<Long> queryKeys(FeedKeyQuery query, Map<String, Object> params, int limit) {
        query.requireParams(params);
        Map<String, Object> bound = new HashMap<>(params);
        bound.put(FeedKeyQuery.LIMIT_PARAM, Math.max(1, limit));
        return named.queryForList(query.limitedSql(), bound, Long.class);
    }

    public boolean reportConfigExists(String code) {
        return count("SELECT COUNT(*) FROM REPORT_CONFIG WHERE CODE = ?", code) > 0;
    }

    public List<Item> docGrids(String docTypeCode) {
        return jdbc.query("SELECT g.GRID_KEY, g.NAME FROM DOC_TYPE_GRID g JOIN DOC_TYPE t ON t.DOC_TYPE_ID = g.DOC_TYPE_ID"
                        + " WHERE t.DOC_TYPE_CODE = ? ORDER BY g.SORT_ORDER, g.DOC_TYPE_GRID_ID",
                (rs, i) -> new Item(rs.getString(1), rs.getString(2)), docTypeCode);
    }

    /** Trường của loại chứng từ: {@code gridKey == null} ⇒ vùng đầu (ngoài lưới), ngược lại ⇒ cột của lưới đó. */
    public List<Item> docFields(String docTypeCode, String gridKey) {
        String sql = gridKey == null ? DOC_FIELDS_HEADER_SQL : DOC_FIELDS_GRID_SQL;
        Object[] args = gridKey == null ? new Object[]{docTypeCode} : new Object[]{docTypeCode, gridKey};
        return jdbc.query(sql, (rs, i) -> new Item(rs.getString(1), rs.getString(2)), args);
    }

    /** FIELD_KEY đã có ở bản báo cáo gần nhất của {@code REPORT_CONFIG.CODE} (nguồn gợi ý cho GRID ROWS). */
    public List<Item> reportAttrKeys(String reportCode) {
        return jdbc.query("SELECT DISTINCT FIELD_KEY FROM REPORT_INSTANCE_ATTR WHERE REPORT_INSTANCE_ID = ("
                        + " SELECT MAX(i.REPORT_INSTANCE_ID) FROM REPORT_INSTANCE i JOIN REPORT_CONFIG c"
                        + " ON c.REPORT_CONFIG_ID = i.REPORT_CONFIG_ID WHERE c.CODE = ? AND EXISTS ("
                        + " SELECT 1 FROM REPORT_INSTANCE_ATTR a WHERE a.REPORT_INSTANCE_ID = i.REPORT_INSTANCE_ID))"
                        + " ORDER BY FIELD_KEY",
                (rs, i) -> new Item(rs.getString(1), rs.getString(1)), reportCode);
    }

    private long count(String sql, Object arg) {
        Long n = jdbc.queryForObject(sql, Long.class, arg);
        return n == null ? 0 : n;
    }
}
