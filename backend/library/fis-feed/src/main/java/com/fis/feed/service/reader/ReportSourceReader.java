package com.fis.feed.service.reader;

import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedFieldDef;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import com.fis.feed.model.SourceRecord.GridRow;
import com.fis.feed.schema.FeedSchemaGuard;
import com.fis.feed.service.FeedValueCoercer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Nguồn {@code REPORT}: {@code REPORT_INSTANCE} (cột vùng đầu) + {@code REPORT_INSTANCE_ATTR} (mảng {@code ROWS}, EAV theo
 * {@code ROW_NO}/{@code FIELD_KEY}). Báo cáo chọn theo {@code REPORT_CONFIG.CODE}. Số liệu lưu chuỗi (quy ước
 * {@code DOC_ATTR.VALUE}), không có {@code DATA_TYPE} để ép nên giữ nguyên chuỗi.
 */
@Component
public class ReportSourceReader implements SourceReader {

    private static final String INSTANCE = "REPORT_INSTANCE";
    private static final String COL_REPORT_INSTANCE_ID = "REPORT_INSTANCE_ID";

    private final NamedParameterJdbcTemplate jdbc;
    private final FeedSchemaGuard guard;

    public ReportSourceReader(JdbcTemplate jdbcTemplate, FeedSchemaGuard guard) {
        this.jdbc = new NamedParameterJdbcTemplate(jdbcTemplate);
        this.guard = guard;
    }

    @Override
    public String kind() {
        return FeedKind.REPORT;
    }

    @Override
    public List<SourceRecord> read(FeedDefinition def, List<String> keys) {
        List<Long> ids = SourceReaderSupport.numericKeys(keys);
        if (ids.isEmpty()) {
            return List.of();
        }
        // KHÔNG SELECT *: khoá + cột đã cấu hình (cột lạ/nhạy cảm => FeedConfigException) + cột hệ thống
        Set<String> columns = SourceReaderSupport.columnSet(COL_REPORT_INSTANCE_ID);
        for (FeedFieldDef f : def.headReadFields()) {
            columns.add(guard.column(INSTANCE, f.sourceRef()));
        }
        columns.addAll(guard.systemColumns(INSTANCE));
        List<Map<String, Object>> rows = SourceReaderSupport.rows(jdbc,
                "SELECT " + SourceReaderSupport.selectList(columns, "i") + " FROM " + INSTANCE + " i JOIN REPORT_CONFIG c ON c.REPORT_CONFIG_ID = i.REPORT_CONFIG_ID"
                        + " WHERE i.REPORT_INSTANCE_ID IN (:ids) AND c.CODE = :code" + filterClause(def)
                        + " ORDER BY i.REPORT_INSTANCE_ID",
                SourceReaderSupport.params(def, ids).addValue("code", def.sourceRef()));
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> found = rows.stream().map(r -> ((Number) r.get(COL_REPORT_INSTANCE_ID)).longValue()).toList();
        Map<Long, List<GridRow>> data = readRows(def, found);

        List<SourceRecord> out = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            long id = ((Number) row.get(COL_REPORT_INSTANCE_ID)).longValue();
            Map<String, Object> head = new LinkedHashMap<>();
            for (FeedFieldDef f : def.headReadFields()) {
                head.put(f.sourceRef(), FeedValueCoercer.fromDb(row.get(f.sourceRef().toUpperCase(Locale.ROOT))));
            }
            Map<String, List<GridRow>> grids = new LinkedHashMap<>();
            for (FeedFieldDef g : def.gridDefs()) {
                grids.put(g.gridKey(), data.getOrDefault(id, List.of()));
            }
            out.add(new SourceRecord(String.valueOf(id), SourceReaderSupport.softDeleted(row),
                    SourceReaderSupport.text(row.get("APPROVAL_STATUS")), SourceReaderSupport.updatedAt(row), head,
                    grids));
        }
        return out;
    }

    @Override
    public List<String> scanKeys(FeedDefinition def, String after, int limit) {
        long from = after == null ? 0L : Long.parseLong(after);
        List<Map<String, Object>> rows = SourceReaderSupport.rows(jdbc,
                "SELECT i.REPORT_INSTANCE_ID FROM " + INSTANCE + " i JOIN REPORT_CONFIG c"
                        + " ON c.REPORT_CONFIG_ID = i.REPORT_CONFIG_ID WHERE c.CODE = :code"
                        + " AND i.REPORT_INSTANCE_ID > :after" + filterClause(def)
                        + " ORDER BY i.REPORT_INSTANCE_ID FETCH FIRST " + Math.max(1, limit) + " ROWS ONLY",
                SourceReaderSupport.params(def, List.of()).addValue("code", def.sourceRef()).addValue("after", from));
        return rows.stream().map(r -> SourceReaderSupport.keyText(r.get(COL_REPORT_INSTANCE_ID))).toList();
    }

    private String filterClause(FeedDefinition def) {
        if (!def.hasFilter()) {
            return "";
        }
        return " AND i." + guard.column(INSTANCE, def.filterColumn()) + " IN (:" + SourceReaderSupport.P_FILTER + ")";
    }

    /** Số liệu ROWS: một phần tử mỗi ROW_NO, ô khoá theo FIELD_KEY đã chọn. */
    private Map<Long, List<GridRow>> readRows(FeedDefinition def, List<Long> ids) {
        Map<Long, List<GridRow>> out = new LinkedHashMap<>();
        List<FeedFieldDef> fields = def.gridFields(FeedKind.REPORT_ROWS).stream().filter(f -> !f.isConstant()).toList();
        if (fields.isEmpty()) {
            return out;
        }
        Set<String> keys = new LinkedHashSet<>();
        fields.forEach(f -> keys.add(f.sourceRef()));
        List<Map<String, Object>> rows = SourceReaderSupport.rows(jdbc,
                "SELECT REPORT_INSTANCE_ID, ROW_NO, FIELD_KEY, VALUE AS V FROM REPORT_INSTANCE_ATTR"
                        + " WHERE REPORT_INSTANCE_ID IN (:ids) AND FIELD_KEY IN (:keys) ORDER BY REPORT_INSTANCE_ID, ROW_NO",
                new MapSqlParameterSource("ids", ids).addValue("keys", List.copyOf(keys)));
        Map<Long, Map<Integer, Map<String, Object>>> byInst = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            byInst.computeIfAbsent(((Number) r.get(COL_REPORT_INSTANCE_ID)).longValue(), k -> new TreeMap<>())
                    .computeIfAbsent(((Number) r.get("ROW_NO")).intValue(), k -> new LinkedHashMap<>())
                    .put(String.valueOf(r.get("FIELD_KEY")), SourceReaderSupport.text(r.get("V")));
        }
        byInst.forEach((id, byRow) -> {
            List<GridRow> list = new ArrayList<>();
            byRow.forEach((n, cells) -> list.add(new GridRow(n, cells)));
            out.put(id, list);
        });
        return out;
    }
}
