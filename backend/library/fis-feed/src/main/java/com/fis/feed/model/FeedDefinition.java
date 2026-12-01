package com.fis.feed.model;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ảnh chụp bất biến của một {@code FEED_CONFIG} + toàn bộ {@code FEED_FIELD}. Reader/builder chỉ làm việc với
 * kiểu này nên dùng chung cho listener, preview và nạp lần đầu.
 */
public record FeedDefinition(Long id, String sourceKind, String sourceRef, String filterColumn,
                             List<String> filterValues, String targetTable, String sourceCode,
                             String schemaVersion, String connectionName, String topic, boolean active,
                             List<FeedFieldDef> fields, String keyStyle) {

    /** Kiểu tên khoá lạ/null (cấu hình sửa tay) ⇒ SNAKE: đường ráp không bao giờ ném. */
    public FeedDefinition {
        // null/rỗng/lạ (cấu hình dựng tay, cột thiếu) ⇒ SNAKE: giữ hành vi trước §9, không bao giờ ném
        String parsed = keyStyle == null || keyStyle.isBlank() ? null : FeedKeyStyle.parse(keyStyle);
        keyStyle = parsed == null ? FeedKeyStyle.SNAKE : parsed;
    }

    /** Dựng không chỉ định kiểu khoá ⇒ SNAKE (hành vi trước §9). */
    public FeedDefinition(Long id, String sourceKind, String sourceRef, String filterColumn,
                          List<String> filterValues, String targetTable, String sourceCode,
                          String schemaVersion, String connectionName, String topic, boolean active,
                          List<FeedFieldDef> fields) {
        this(id, sourceKind, sourceRef, filterColumn, filterValues, targetTable, sourceCode, schemaVersion,
                connectionName, topic, active, fields, FeedKeyStyle.SNAKE);
    }

    public static List<String> splitValues(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
    }

    public boolean hasFilter() {
        return filterColumn != null && !filterColumn.isBlank() && !filterValues.isEmpty();
    }

    /** Trường vùng đầu (MAIN/DATA, không thuộc lưới), đúng thứ tự cấu hình. */
    public List<FeedFieldDef> headFields() {
        return fields.stream().filter(f -> f.gridKey() == null && !f.isGrid()).toList();
    }

    /** Trường vùng đầu CẦN ĐỌC từ nguồn (bỏ trường giá trị hằng {@code =...}). */
    public List<FeedFieldDef> headReadFields() {
        return headFields().stream().filter(f -> !f.isConstant()).toList();
    }

    /** Dòng GRID (tên mảng) theo thứ tự cấu hình. */
    public List<FeedFieldDef> gridDefs() {
        return fields.stream().filter(FeedFieldDef::isGrid).toList();
    }

    /** Trường của một lưới (không gồm dòng GRID đặt tên mảng). */
    public List<FeedFieldDef> gridFields(String gridKey) {
        return fields.stream().filter(f -> !f.isGrid() && gridKey.equals(f.gridKey())).toList();
    }

    /** Trường CẦN ĐỌC theo lưới (bỏ giá trị hằng): GRID_KEY → các trường, giữ thứ tự. */
    public Map<String, List<FeedFieldDef>> gridFieldsByKey() {
        Map<String, List<FeedFieldDef>> map = new LinkedHashMap<>();
        for (FeedFieldDef g : gridDefs()) {
            map.put(g.gridKey(), gridFields(g.gridKey()).stream().filter(f -> !f.isConstant()).toList());
        }
        return map;
    }
}
