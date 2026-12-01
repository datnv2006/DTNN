package com.fis.file.document.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Generic, template-agnostic payload for filling a DOCX template.
 *
 * <p>Every document (biên bản) only needs to supply key/value pairs — no per-document code:
 * <ul>
 *     <li>{@link #placeholders} — document-level {@code ${KEY}} replacements (e.g. {@code ${CONTRACT_NO}}).</li>
 *     <li>{@link #rows} — optional repeating table rows. The filler locates the single template
 *         row that contains {@code ${...}} placeholders, then clones it once per entry, replacing
 *         each row's own {@code ${KEY}} tokens.</li>
 *     <li>{@link #gridRows} — optional repeating rows grouped by grid (lưới). Each table of the template
 *         is matched to the grid whose placeholders appear in its template row, so one template can
 *         repeat several grids. Declare a grid with {@link #declareGrid} even when it has no row, so its
 *         template row is blanked instead of printing raw {@code ${...}}.</li>
 * </ul>
 *
 * <p>Placeholder syntax is {@code ${KEY}}. Null values are rendered as empty strings.
 */
public class DocxFillData {

    private final Map<String, String> placeholders = new LinkedHashMap<>();
    private final List<Map<String, String>> rows = new ArrayList<>();
    private final Map<String, Set<String>> gridPlaceholders = new LinkedHashMap<>();
    private final Map<String, List<Map<String, String>>> gridRows = new LinkedHashMap<>();

    public static DocxFillData create() {
        return new DocxFillData();
    }

    /**
     * Add / override a single document-level placeholder. Key may be given with or without
     * the {@code ${...}} wrapper — it is normalized to {@code ${KEY}}.
     */
    public DocxFillData put(String key, Object value) {
        placeholders.put(normalizeKey(key), value == null ? "" : String.valueOf(value));
        return this;
    }

    /** Bulk add document-level placeholders. */
    public DocxFillData putAll(Map<String, ?> values) {
        if (values != null) {
            values.forEach(this::put);
        }
        return this;
    }

    /** Add one repeating table row as its own key/value map. */
    public DocxFillData addRow(Map<String, ?> row) {
        Map<String, String> normalized = new LinkedHashMap<>();
        if (row != null) {
            row.forEach((k, v) -> normalized.put(normalizeKey(k), v == null ? "" : String.valueOf(v)));
        }
        rows.add(normalized);
        return this;
    }

    /** Add multiple repeating table rows. */
    public DocxFillData addRows(List<? extends Map<String, ?>> rowList) {
        if (rowList != null) {
            rowList.forEach(this::addRow);
        }
        return this;
    }

    /** Declare a grid and the placeholders of its columns (with or without the {@code ${...}} wrapper). */
    public DocxFillData declareGrid(String gridKey, Collection<String> placeholderKeys) {
        Set<String> keys = gridPlaceholders.computeIfAbsent(gridKey, k -> new LinkedHashSet<>());
        if (placeholderKeys != null) {
            placeholderKeys.forEach(k -> keys.add(normalizeKey(k)));
        }
        gridRows.computeIfAbsent(gridKey, k -> new ArrayList<>());
        return this;
    }

    /** Add one repeating row of a grid. The row is also kept in {@link #getRows()} for single-grid callers. */
    public DocxFillData addGridRow(String gridKey, Map<String, ?> row) {
        addRow(row);
        Map<String, String> normalized = rows.get(rows.size() - 1);
        Set<String> keys = gridPlaceholders.computeIfAbsent(gridKey, k -> new LinkedHashSet<>());
        keys.addAll(normalized.keySet());
        gridRows.computeIfAbsent(gridKey, k -> new ArrayList<>()).add(normalized);
        return this;
    }

    public Map<String, String> getPlaceholders() {
        return placeholders;
    }

    public List<Map<String, String>> getRows() {
        return rows;
    }

    public boolean hasRows() {
        return !rows.isEmpty();
    }

    public Map<String, Set<String>> getGridPlaceholders() {
        return gridPlaceholders;
    }

    public Map<String, List<Map<String, String>>> getGridRows() {
        return gridRows;
    }

    /** True when rows were supplied per grid ({@link #declareGrid} / {@link #addGridRow}). */
    public boolean hasGrids() {
        return !gridPlaceholders.isEmpty();
    }

    private static String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            return key;
        }
        String k = key.trim();
        if (k.startsWith("${") && k.endsWith("}")) {
            return k;
        }
        return "${" + k + "}";
    }
}
