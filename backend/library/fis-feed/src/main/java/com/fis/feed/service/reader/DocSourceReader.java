package com.fis.feed.service.reader;

import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedFieldDef;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import com.fis.feed.model.SourceRecord.GridRow;
import com.fis.feed.schema.FeedSchemaGuard;
import com.fis.feed.service.FeedSourceMetadata;
import com.fis.feed.service.FeedSourceMetadata.FieldKeyMeta;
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
 * Nguồn {@code DOC}: {@code DOC_HEADER} + {@code DOC_ATTR} + {@code DOC_CONTENT} + {@code DOC_CROSS_REF} (vùng đầu) và
 * {@code DOC_GRID_ATTR} (mảng). Bảng viết cứng; chỉ tên CỘT của {@code DOC_HEADER} (trường cấu hình, cột lọc) là động và
 * đi qua {@link FeedSchemaGuard}. Giá trị luôn bind.
 */
@Component
public class DocSourceReader implements SourceReader {

    private static final String HEADER = "DOC_HEADER";
    private static final String COL_DOC_HEADER_ID = "DOC_HEADER_ID";
    /** Giá trị {@code STORAGE} của trường nội dung và tên cột nội dung của {@code DOC_CONTENT}. */
    private static final String CONTENT = "CONTENT";
    private static final String P_TYPE = "dt";

    private final NamedParameterJdbcTemplate jdbc;
    private final FeedSchemaGuard guard;
    private final FeedSourceMetadata metadata;

    public DocSourceReader(JdbcTemplate jdbcTemplate, FeedSchemaGuard guard, FeedSourceMetadata metadata) {
        this.jdbc = new NamedParameterJdbcTemplate(jdbcTemplate);
        this.guard = guard;
        this.metadata = metadata;
    }

    @Override
    public String kind() {
        return FeedKind.DOC;
    }

    @Override
    public List<SourceRecord> read(FeedDefinition def, List<String> keys) {
        List<Long> ids = SourceReaderSupport.numericKeys(keys);
        if (ids.isEmpty()) {
            return List.of();
        }
        Set<String> refs = new LinkedHashSet<>();
        def.headReadFields().forEach(f -> refs.add(f.sourceRef()));
        Map<String, FieldKeyMeta> metas = metadata.fieldKeys(refs);

        // KHÔNG SELECT *: chỉ cột đã cấu hình + cột hệ thống cho envelope (không đọc CLOB/cột nhạy cảm thừa)
        Set<String> headerColumns = SourceReaderSupport.columnSet(COL_DOC_HEADER_ID);
        headerColumns.addAll(guard.systemColumns(HEADER));
        for (FeedFieldDef f : def.headReadFields()) {
            FieldKeyMeta m = metas.get(f.sourceRef());
            if (m == null || (!m.isCrossRef() && !"ATTR".equals(m.storage()) && !CONTENT.equals(m.storage()))) {
                headerColumn(f.sourceRef()).ifPresent(headerColumns::add);
            }
        }
        List<Map<String, Object>> headers = SourceReaderSupport.rows(jdbc,
                "SELECT " + SourceReaderSupport.selectList(headerColumns, null) + " FROM " + HEADER + " WHERE DOC_HEADER_ID IN (:ids) AND DOC_TYPE_CODE = :dt" + filterClause(def)
                        + " ORDER BY DOC_HEADER_ID",
                SourceReaderSupport.params(def, ids).addValue(P_TYPE, def.sourceRef()));
        if (headers.isEmpty()) {
            return List.of();
        }
        List<Long> found = headers.stream().map(r -> ((Number) r.get(COL_DOC_HEADER_ID)).longValue()).toList();

        Map<Long, Map<String, Object>> heads = new LinkedHashMap<>();
        for (Long id : found) {
            heads.put(id, new LinkedHashMap<>());
        }
        fillHead(def, found, headers, metas, heads);
        Map<Long, Map<String, List<GridRow>>> grids = readGrids(def, found);

        List<SourceRecord> out = new ArrayList<>(headers.size());
        for (Map<String, Object> h : headers) {
            Long id = ((Number) h.get(COL_DOC_HEADER_ID)).longValue();
            out.add(new SourceRecord(String.valueOf(id), SourceReaderSupport.softDeleted(h),
                    SourceReaderSupport.text(h.get("APPROVAL_STATUS")), SourceReaderSupport.updatedAt(h),
                    heads.get(id), grids.getOrDefault(id, emptyGrids(def))));
        }
        return out;
    }

    @Override
    public List<String> scanKeys(FeedDefinition def, String after, int limit) {
        long from = after == null ? 0L : Long.parseLong(after);
        List<Map<String, Object>> rows = SourceReaderSupport.rows(jdbc,
                "SELECT DOC_HEADER_ID FROM " + HEADER + " WHERE DOC_TYPE_CODE = :dt AND DOC_HEADER_ID > :after"
                        + filterClause(def) + " ORDER BY DOC_HEADER_ID FETCH FIRST " + Math.max(1, limit) + " ROWS ONLY",
                SourceReaderSupport.params(def, List.of()).addValue(P_TYPE, def.sourceRef()).addValue("after", from));
        return rows.stream().map(r -> SourceReaderSupport.keyText(r.get(COL_DOC_HEADER_ID))).toList();
    }

    /** Điều kiện lọc cấu hình; tên cột phải có thật ở DOC_HEADER (qua guard), giá trị bind. */
    private String filterClause(FeedDefinition def) {
        if (!def.hasFilter()) {
            return "";
        }
        return " AND " + guard.column(HEADER, def.filterColumn()) + " IN (:" + SourceReaderSupport.P_FILTER + ")";
    }

    private void fillHead(FeedDefinition def, List<Long> ids, List<Map<String, Object>> headers,
                          Map<String, FieldKeyMeta> metas, Map<Long, Map<String, Object>> heads) {
        Set<String> attr = new LinkedHashSet<>();
        Set<String> headerFallback = new LinkedHashSet<>();
        Set<String> content = new LinkedHashSet<>();
        Map<String, List<String>> xref = new LinkedHashMap<>();
        for (FeedFieldDef f : def.headReadFields()) {
            FieldKeyMeta m = metas.get(f.sourceRef());
            if (m == null) {
                putColumn(f, headers, heads); // không có trong DOC_FIELD_KEY: chỉ có thể là cột DOC_HEADER
            } else if (m.isCrossRef()) {
                if (m.linkType() != null && !m.linkType().isBlank()) {
                    xref.computeIfAbsent(m.linkType(), k -> new ArrayList<>()).add(f.sourceRef());
                }
            } else if ("ATTR".equals(m.storage())) {
                attr.add(f.sourceRef());
            } else if (CONTENT.equals(m.storage())) {
                content.add(f.sourceRef());
            } else {
                putColumn(f, headers, heads);
                headerFallback.add(f.sourceRef());
            }
        }
        readKeyValue("DOC_ATTR", "VALUE", ids, attr, metas, heads);
        fillHeaderFromAttr(ids, headerFallback, metas, heads);
        readKeyValue("DOC_CONTENT", CONTENT, ids, content, metas, heads);
        readCrossRef(ids, xref, heads);
    }

    /**
     * Cột DOC_HEADER ứng với trường: cùng tên (không phân biệt hoa thường), không khớp thì thử camelCase ⇒ SNAKE_CASE
     * ({@code docNo} ⇒ {@code DOC_NO}). Cột phải tồn tại và không thuộc nhóm nhạy cảm (qua guard).
     */
    private java.util.Optional<String> headerColumn(String ref) {
        if (guard.hasColumn(HEADER, ref)) {
            return java.util.Optional.of(ref.toUpperCase(Locale.ROOT));
        }
        String snake = snake(ref);
        return guard.hasColumn(HEADER, snake) ? java.util.Optional.of(snake) : java.util.Optional.empty();
    }

    private void putColumn(FeedFieldDef f, List<Map<String, Object>> headers, Map<Long, Map<String, Object>> heads) {
        String column = headerColumn(f.sourceRef()).orElse(null);
        if (column == null) {
            return;
        }
        for (Map<String, Object> h : headers) {
            Object v = FeedValueCoercer.fromDb(h.get(column));
            heads.get(((Number) h.get(COL_DOC_HEADER_ID)).longValue()).put(f.sourceRef(), v);
        }
    }

    static String snake(String camel) {
        return camel.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toUpperCase(Locale.ROOT);
    }

    /**
     * Khoá STORAGE=HEADER mà cột DOC_HEADER rỗng ⇒ lấy DOC_ATTR cùng khoá. config-engine chỉ ghi cột khi entity
     * {@code DocHeader} có map cột đó, còn lại giữ ở DOC_ATTR (vd {@code TOTAL_QTY}: đo DEV 02/11 1946/2109 chứng từ có
     * DOC_ATTR nhưng cột NULL) — thiếu bước này là bản tin mất trường mà không báo gì.
     */
    private void fillHeaderFromAttr(List<Long> ids, Set<String> keys, Map<String, FieldKeyMeta> metas,
                                    Map<Long, Map<String, Object>> heads) {
        if (keys.isEmpty()) {
            return;
        }
        Map<Long, Map<String, Object>> fromAttr = new LinkedHashMap<>();
        for (Long id : ids) {
            fromAttr.put(id, new LinkedHashMap<>());
        }
        readKeyValue("DOC_ATTR", "VALUE", ids, keys, metas, fromAttr);
        fromAttr.forEach((id, values) -> values.forEach((key, value) -> {
            if (value != null && heads.get(id).get(key) == null) {
                heads.get(id).put(key, value);
            }
        }));
    }

    /** Bảng/cột giá trị là hằng của lớp này, không đến từ cấu hình. */
    private void readKeyValue(String table, String valueColumn, List<Long> ids, Set<String> wanted,
                              Map<String, FieldKeyMeta> metas, Map<Long, Map<String, Object>> heads) {
        if (wanted.isEmpty()) {
            return;
        }
        List<Map<String, Object>> rows = SourceReaderSupport.rows(jdbc,
                "SELECT DOC_HEADER_ID, FIELD_KEY, " + valueColumn + " AS V FROM " + table
                        + " WHERE DOC_HEADER_ID IN (:ids) AND FIELD_KEY IN (:keys)",
                new MapSqlParameterSource("ids", ids).addValue("keys", List.copyOf(wanted)));
        for (Map<String, Object> r : rows) {
            String key = String.valueOf(r.get("FIELD_KEY"));
            FieldKeyMeta m = metas.get(key);
            heads.get(((Number) r.get(COL_DOC_HEADER_ID)).longValue()).put(key,
                    FeedValueCoercer.fromText(SourceReaderSupport.text(r.get("V")), m == null ? null : m.dataType()));
        }
    }

    /** XREF: LINK_DOC_NO theo LINK_TYPE; nhiều dòng nối bằng ", ". */
    private void readCrossRef(List<Long> ids, Map<String, List<String>> fieldsByLinkType,
                              Map<Long, Map<String, Object>> heads) {
        if (fieldsByLinkType.isEmpty()) {
            return;
        }
        List<Map<String, Object>> rows = SourceReaderSupport.rows(jdbc,
                "SELECT DOC_HEADER_ID, LINK_TYPE, LINK_DOC_NO FROM DOC_CROSS_REF WHERE DOC_HEADER_ID IN (:ids)"
                        + " AND LINK_TYPE IN (:lt) AND LINK_DOC_NO IS NOT NULL ORDER BY DOC_HEADER_ID, SEQ_NO, CROSS_REF_ID",
                new MapSqlParameterSource("ids", ids).addValue("lt", List.copyOf(fieldsByLinkType.keySet())));
        Map<Long, Map<String, List<String>>> joined = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            joined.computeIfAbsent(((Number) r.get(COL_DOC_HEADER_ID)).longValue(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(String.valueOf(r.get("LINK_TYPE")), k -> new ArrayList<>())
                    .add(String.valueOf(r.get("LINK_DOC_NO")));
        }
        joined.forEach((id, byType) -> byType.forEach((type, nos) -> {
            for (String field : fieldsByLinkType.get(type)) {
                heads.get(id).put(field, String.join(", ", nos));
            }
        }));
    }

    private Map<Long, Map<String, List<GridRow>>> readGrids(FeedDefinition def, List<Long> ids) {
        Map<Long, Map<String, List<GridRow>>> out = new LinkedHashMap<>();
        for (Map.Entry<String, List<FeedFieldDef>> g : def.gridFieldsByKey().entrySet()) {
            List<FeedFieldDef> fields = g.getValue();
            if (fields.isEmpty()) {
                continue;
            }
            Set<String> keys = new LinkedHashSet<>();
            fields.forEach(f -> keys.add(f.sourceRef()));
            Map<String, FieldKeyMeta> metas = metadata.fieldKeys(keys);
            List<Map<String, Object>> rows = SourceReaderSupport.rows(jdbc,
                    "SELECT DOC_HEADER_ID, ROW_NO, FIELD_KEY, VALUE AS V FROM DOC_GRID_ATTR WHERE DOC_HEADER_ID IN (:ids)"
                            + " AND GRID_KEY = :g AND FIELD_KEY IN (:keys) ORDER BY DOC_HEADER_ID, ROW_NO",
                    new MapSqlParameterSource("ids", ids).addValue("g", g.getKey()).addValue("keys", List.copyOf(keys)));
            Map<Long, Map<Integer, Map<String, Object>>> byDoc = new LinkedHashMap<>();
            for (Map<String, Object> r : rows) {
                String key = String.valueOf(r.get("FIELD_KEY"));
                FieldKeyMeta m = metas.get(key);
                byDoc.computeIfAbsent(((Number) r.get(COL_DOC_HEADER_ID)).longValue(), k -> new TreeMap<>())
                        .computeIfAbsent(((Number) r.get("ROW_NO")).intValue(), k -> new LinkedHashMap<>())
                        .put(key, FeedValueCoercer.fromText(SourceReaderSupport.text(r.get("V")),
                                m == null ? null : m.dataType()));
            }
            byDoc.forEach((id, byRow) -> {
                List<GridRow> list = new ArrayList<>();
                byRow.forEach((rowNo, cells) -> list.add(new GridRow(rowNo, cells)));
                out.computeIfAbsent(id, k -> new LinkedHashMap<>()).put(g.getKey(), list);
            });
        }
        // lưới không có dòng nào vẫn phải có mặt (mảng rỗng) để Kho thay cả bộ
        out.values().forEach(m -> def.gridDefs().forEach(d -> m.putIfAbsent(d.gridKey(), List.of())));
        return out;
    }

    private static Map<String, List<GridRow>> emptyGrids(FeedDefinition def) {
        Map<String, List<GridRow>> m = new LinkedHashMap<>();
        def.gridDefs().forEach(d -> m.put(d.gridKey(), List.of()));
        return m;
    }
}
