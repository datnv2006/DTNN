package com.fis.feed.service.reader;

import com.fis.feed.model.FeedDefinition;
import com.fis.feed.service.FeedValueCoercer;
import org.springframework.jdbc.core.ColumnMapRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Tiện ích dùng chung của ba reader: chạy câu có bind, đọc cột chuẩn của bản tin (STATUS, APPROVAL_STATUS, thời điểm). */
final class SourceReaderSupport {

    static final String P_IDS = "ids";
    static final String P_FILTER = "fv";

    private SourceReaderSupport() {
    }

    /** Chạy SELECT (tên đã qua guard, giá trị bind) trả mỗi dòng một map khoá theo tên cột (không phân biệt hoa thường). */
    static List<Map<String, Object>> rows(NamedParameterJdbcTemplate jdbc, String sql, MapSqlParameterSource params) {
        ColumnMapRowMapper base = new ColumnMapRowMapper();
        // Chuyển CLOB thành chuỗi NGAY trong lúc con trỏ còn mở (đọc sau khi query trả về là LOB đã đóng)
        return jdbc.query(sql, params, (rs, i) -> {
            Map<String, Object> row = base.mapRow(rs, i);
            row.replaceAll((k, v) -> v instanceof java.sql.Clob ? FeedValueCoercer.fromDb(v) : v);
            return row;
        });
    }

    static MapSqlParameterSource params(FeedDefinition def, Object ids) {
        MapSqlParameterSource p = new MapSqlParameterSource(P_IDS, ids);
        if (def.hasFilter()) {
            p.addValue(P_FILTER, def.filterValues());
        }
        return p;
    }

    /** Thêm cột vào danh sách select nếu chưa có (giữ thứ tự, bỏ trùng không phân biệt hoa thường). */
    static Set<String> columnSet(String... fixed) {
        Set<String> cols = new LinkedHashSet<>();
        Collections.addAll(cols, fixed);
        return cols;
    }

    /** {@code STATUS = 0} ⇒ coi là đã xoá (xoá mềm). Cột không có/NULL ⇒ chưa xoá. */
    static boolean softDeleted(Map<String, Object> row) {
        Object status = row.get("STATUS");
        return status instanceof Number n && n.intValue() == 0;
    }

    static String text(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    /** {@code UPDATED_AT}, rỗng thì {@code CREATED_AT}, rỗng thì {@code UPLOADED_AT} (cột nào bảng có). */
    static OffsetDateTime updatedAt(Map<String, Object> row) {
        for (String column : new String[]{"UPDATED_AT", "CREATED_AT", "UPLOADED_AT"}) {
            OffsetDateTime t = FeedValueCoercer.toOffset(row.get(column));
            if (t != null) {
                return t;
            }
        }
        return null;
    }

    /** Ghép danh sách cột đã qua guard thành đoạn SELECT; {@code alias} rỗng thì không tiền tố. */
    static String selectList(Set<String> columns, String alias) {
        String prefix = alias == null ? "" : alias + ".";
        return columns.stream().map(c -> prefix + c).collect(java.util.stream.Collectors.joining(", "));
    }

    /** Khoá dạng chuỗi chuẩn: số nguyên không dấu thập phân, thừa số 0 bị bỏ. */
    static String keyText(Object v) {
        if (v instanceof BigDecimal d) {
            return d.stripTrailingZeros().toPlainString();
        }
        return v == null ? null : String.valueOf(v);
    }

    /** Khoá số của DOC/REPORT; khoá không phải số ⇒ bỏ qua (không thể là DOC_HEADER_ID). */
    static List<Long> numericKeys(List<String> keys) {
        List<Long> ids = new ArrayList<>(keys.size());
        for (String k : keys) {
            try {
                ids.add(Long.valueOf(k.trim()));
            } catch (NumberFormatException e) {
                // khoá lạ: bỏ qua
            }
        }
        return ids;
    }

    static <K, V> Map<K, V> newMap() {
        return new LinkedHashMap<>();
    }
}
