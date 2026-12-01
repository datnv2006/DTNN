package com.fis.feed.service.reader;

import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedFieldDef;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import com.fis.feed.schema.FeedSchemaGuard;
import com.fis.feed.service.FeedValueCoercer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Nguồn {@code TABLE}: bảng thường (danh mục, STOCK_*...). Tên bảng, khoá chính, mọi tên cột đều qua
 * {@link FeedSchemaGuard} (regex định danh + {@code USER_TAB_COLUMNS}); giá trị khoá/lọc luôn bind.
 */
@Component
public class TableSourceReader implements SourceReader {

    private final NamedParameterJdbcTemplate jdbc;
    private final FeedSchemaGuard guard;

    public TableSourceReader(JdbcTemplate jdbcTemplate, FeedSchemaGuard guard) {
        this.jdbc = new NamedParameterJdbcTemplate(jdbcTemplate);
        this.guard = guard;
    }

    @Override
    public String kind() {
        return FeedKind.TABLE;
    }

    @Override
    public List<SourceRecord> read(FeedDefinition def, List<String> keys) {
        String table = guard.feedTable(def.sourceRef()); // ngoài allowlist => FeedConfigException, không chạy câu nào
        String pk = guard.primaryKey(table);
        List<Object> ids = bindKeys(table, pk, keys);
        if (ids.isEmpty()) {
            return List.of();
        }
        // KHÔNG SELECT *: khoá chính + cột đã cấu hình (cột lạ/nhạy cảm => FeedConfigException) + cột hệ thống
        Set<String> columns = SourceReaderSupport.columnSet(pk);
        for (FeedFieldDef f : def.headReadFields()) {
            columns.add(guard.column(table, f.sourceRef()));
        }
        columns.addAll(guard.systemColumns(table));
        List<Map<String, Object>> rows = SourceReaderSupport.rows(jdbc,
                "SELECT " + SourceReaderSupport.selectList(columns, null) + " FROM " + table + " WHERE " + pk + " IN (:ids)" + filterClause(def, table),
                SourceReaderSupport.params(def, ids));
        List<SourceRecord> out = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, Object> head = new LinkedHashMap<>();
            for (FeedFieldDef f : def.headReadFields()) {
                head.put(f.sourceRef(), FeedValueCoercer.fromDb(row.get(f.sourceRef().toUpperCase(Locale.ROOT))));
            }
            out.add(new SourceRecord(SourceReaderSupport.keyText(row.get(pk)), SourceReaderSupport.softDeleted(row),
                    SourceReaderSupport.text(row.get("APPROVAL_STATUS")), SourceReaderSupport.updatedAt(row), head,
                    Map.of()));
        }
        return out;
    }

    @Override
    public List<String> scanKeys(FeedDefinition def, String after, int limit) {
        String table = guard.feedTable(def.sourceRef());
        String pk = guard.primaryKey(table);
        boolean numeric = isNumeric(table, pk);
        // Lô đầu KHÔNG có điều kiện mốc: '' là NULL trong Oracle nên "pk > ''" luôn UNKNOWN => quét 0 dòng (C4)
        String afterClause = after == null ? "1 = 1" : pk + " > :after";
        MapSqlParameterSource params = SourceReaderSupport.params(def, List.of());
        if (after != null) {
            params.addValue("after", bind(after, numeric));
        }
        List<Map<String, Object>> rows = SourceReaderSupport.rows(jdbc,
                "SELECT " + pk + " FROM " + table + " WHERE " + afterClause + filterClause(def, table)
                        + " ORDER BY " + pk + " FETCH FIRST " + Math.max(1, limit) + " ROWS ONLY", params);
        return rows.stream().map(r -> SourceReaderSupport.keyText(r.get(pk))).toList();
    }

    private String filterClause(FeedDefinition def, String table) {
        if (!def.hasFilter()) {
            return "";
        }
        return " AND " + guard.column(table, def.filterColumn()) + " IN (:" + SourceReaderSupport.P_FILTER + ")";
    }

    private List<Object> bindKeys(String table, String pk, List<String> keys) {
        boolean numeric = isNumeric(table, pk);
        List<Object> ids = new ArrayList<>(keys.size());
        for (String k : keys) {
            try {
                ids.add(bind(k, numeric));
            } catch (NumberFormatException e) {
                // khoá không đúng kiểu khoá chính: bỏ qua
            }
        }
        return ids;
    }

    private boolean isNumeric(String table, String pk) {
        return "NUMBER".equals(guard.columns(table).get(pk));
    }

    private static Object bind(String key, boolean numeric) {
        return numeric ? (Object) Long.valueOf(key.trim()) : key;
    }
}
