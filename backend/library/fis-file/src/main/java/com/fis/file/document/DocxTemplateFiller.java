package com.fis.file.document;

import com.fis.file.document.model.DocxFillData;
import jakarta.xml.bind.JAXBElement;
import lombok.extern.slf4j.Slf4j;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Text;
import org.docx4j.wml.Tr;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fills a DOCX template with {@link DocxFillData} using docx4j.
 *
 * <p>Template-agnostic: replaces every {@code ${KEY}} text token in the document, and — when
 * repeating rows are supplied — clones the first table row that contains a placeholder once per
 * row entry. When rows are supplied per grid ({@link DocxFillData#hasGrids()}), every table is
 * matched to the grid whose placeholders appear in its template row, so several grids can repeat
 * in one template. No per-document logic lives here.
 */
@Slf4j
@Component
public class DocxTemplateFiller {

    private static final String TOKEN_PREFIX = "${";
    private static final Pattern TOKEN = Pattern.compile("\\$\\{[^}]+}");
    /**
     * Ô điều kiện của dòng lặp: placeholder {@code ${?KEY}} trong dòng mẫu. Dòng dữ liệu chỉ được in khi MỌI ô điều kiện có
     * giá trị khác rỗng / {@code 0} / {@code false}; ô điều kiện in ra rỗng. Nhờ đó 2 bảng cùng một lưới in được 2 nhóm dòng
     * (vd Thành phần nhóm A / nhóm B) — nhóm do cấu hình ánh xạ ô quyết định, không có mã chứng từ nào ở đây.
     */
    static final String ROW_CONDITION_PREFIX = "${?";
    /** Số thứ tự trong CHÍNH bảng, đếm sau khi lọc dòng theo ô điều kiện: {@code ${#}}. */
    static final String TABLE_SEQ_TOKEN = "${#}";

    /**
     * @param templateBytes raw bytes of the .docx template
     * @param data          placeholders + optional repeating table rows
     * @return filled .docx bytes
     */
    public byte[] fill(byte[] templateBytes, DocxFillData data) throws IOException, Docx4JException {
        if (templateBytes == null || templateBytes.length == 0) {
            throw new IllegalArgumentException("templateBytes is null or empty");
        }
        DocxFillData safe = data != null ? data : DocxFillData.create();

        try (InputStream in = new ByteArrayInputStream(templateBytes)) {
            WordprocessingMLPackage pkg = WordprocessingMLPackage.load(in);
            MainDocumentPart documentPart = pkg.getMainDocumentPart();

            if (safe.hasGrids()) {
                expandGridTables(documentPart, safe);
            } else if (safe.hasRows()) {
                expandTableRows(documentPart, safe.getRows());
            }
            replaceTokens(documentPart, safe.getPlaceholders());

            try (ByteArrayOutputStream os = new ByteArrayOutputStream()) {
                pkg.save(os);
                return os.toByteArray();
            }
        }
    }

    /** Clone the first placeholder-bearing table row once per data row. */
    private void expandTableRows(MainDocumentPart documentPart, List<Map<String, String>> dataRows) {
        List<Object> tables = getAllElements(documentPart, Tbl.class);
        if (tables.isEmpty()) {
            log.warn("Repeating rows supplied but no table found in template");
            return;
        }

        for (Object tableObj : tables) {
            if (expandTable((Tbl) tableObj, dataRows)) {
                return; // only the first table with placeholders is treated as repeating
            }
        }
        log.warn("Repeating rows supplied but no placeholder row found in any table");
    }

    /**
     * Each table whose template row holds placeholders of a declared grid is expanded with that grid's
     * rows. A grid without rows keeps one blank row (placeholders cleared) instead of raw {@code ${...}}.
     * Tables without grid placeholders (e.g. signature blocks) are left to the document-level replace.
     */
    private void expandGridTables(MainDocumentPart documentPart, DocxFillData data) {
        for (Object tableObj : getAllElements(documentPart, Tbl.class)) {
            Tbl table = (Tbl) tableObj;
            GridTemplateRow template = findGridRow(table, data.getGridPlaceholders());
            if (template != null) {
                List<Map<String, String>> gridRows = data.getGridRows().getOrDefault(template.gridKey(), List.of());
                if (gridRows.isEmpty()) {
                    blankRow(template.row(), data.getGridPlaceholders().get(template.gridKey()));
                } else {
                    expandRow(table, template.row(), gridRows);
                }
            }
        }
    }

    /** Dòng mẫu của một lưới trong bảng: dòng ĐẦU TIÊN chứa placeholder của lưới đã khai. */
    private record GridTemplateRow(Tr row, String gridKey) {
    }

    /** Tìm dòng mẫu đầu tiên của bảng chứa placeholder lưới; bảng không có (vd khối chữ ký) → {@code null}. */
    private GridTemplateRow findGridRow(Tbl table, Map<String, Set<String>> gridPlaceholders) {
        for (Object rowObj : getAllElements(table, Tr.class)) {
            Tr row = (Tr) rowObj;
            String gridKey = gridOf(tokensIn(row), gridPlaceholders);
            if (gridKey != null) {
                return new GridTemplateRow(row, gridKey);
            }
        }
        return null;
    }

    private static String gridOf(Set<String> tokens, Map<String, Set<String>> gridPlaceholders) {
        for (Map.Entry<String, Set<String>> e : gridPlaceholders.entrySet()) {
            for (String token : tokens) {
                if (e.getValue().contains(token)) {
                    return e.getKey();
                }
            }
        }
        return null;
    }

    private Set<String> tokensIn(Tr row) {
        StringBuilder text = new StringBuilder();
        for (Object obj : getAllElements(row, Text.class)) {
            String value = ((Text) obj).getValue();
            if (value != null) {
                text.append(value);
            }
        }
        Set<String> tokens = new LinkedHashSet<>();
        Matcher m = TOKEN.matcher(text);
        while (m.find()) {
            tokens.add(m.group());
        }
        return tokens;
    }

    private static Map<String, String> blanks(Set<String> keys) {
        Map<String, String> result = new LinkedHashMap<>();
        if (keys != null) {
            keys.forEach(k -> result.put(k, ""));
        }
        return result;
    }

    /** @return true if the table held a placeholder row and was expanded. */
    private boolean expandTable(Tbl table, List<Map<String, String>> dataRows) {
        Tr templateRow = findTemplateRow(table);
        if (templateRow == null) {
            return false;
        }
        return expandRow(table, templateRow, dataRows);
    }

    /**
     * Clone {@code templateRow} once per data row, in its place. Rows failing a {@code ${?KEY}} condition are skipped;
     * {@code ${#}} numbers the printed rows of this table. No row printed → the template row stays, blanked (a table
     * keeps at least one row).
     */
    private boolean expandRow(Tbl table, Tr templateRow, List<Map<String, String>> dataRows) {
        List<Object> content = table.getContent();
        int insertAt = content.indexOf(templateRow);
        if (insertAt == -1) {
            return false;
        }
        Set<String> conditions = new LinkedHashSet<>();
        for (String token : tokensIn(templateRow)) {
            if (token.startsWith(ROW_CONDITION_PREFIX)) {
                conditions.add(token);
            }
        }

        int offset = 0;
        for (Map<String, String> rowValues : dataRows) {
            if (!passes(conditions, rowValues)) {
                continue;
            }
            Map<String, String> values = new LinkedHashMap<>(rowValues);
            conditions.forEach(c -> values.put(c, ""));
            values.put(TABLE_SEQ_TOKEN, String.valueOf(offset + 1));
            Tr newRow = XmlUtils.deepCopy(templateRow);
            replaceTokensIn(newRow, values);
            content.add(insertAt + offset, newRow);
            offset++;
        }
        if (offset == 0) {
            blankRow(templateRow, null);
            return true;
        }
        content.remove(templateRow);
        return true;
    }

    /** Mọi ô điều kiện của dòng có giá trị "đúng" (khác rỗng, {@code 0}, {@code false}). */
    static boolean passes(Set<String> conditions, Map<String, String> rowValues) {
        for (String c : conditions) {
            String v = rowValues.get(c);
            if (v == null || v.isBlank() || "0".equals(v.trim()) || "false".equalsIgnoreCase(v.trim())) {
                return false;
            }
        }
        return true;
    }

    /** Dòng mẫu không có dữ liệu: xoá mọi placeholder (kể cả ô điều kiện, {@code ${#}}) thay vì in nguyên ${...}. */
    private void blankRow(Tr row, Set<String> declared) {
        Set<String> keys = new LinkedHashSet<>(tokensIn(row));
        if (declared != null) {
            keys.addAll(declared);
        }
        replaceTokensIn(row, blanks(keys));
    }

    private Tr findTemplateRow(Tbl table) {
        for (Object rowObj : getAllElements(table, Tr.class)) {
            Tr row = (Tr) rowObj;
            if (XmlUtils.marshaltoString(row, true).contains(TOKEN_PREFIX)) {
                return row;
            }
        }
        return null;
    }

    private void replaceTokens(Object scope, Map<String, String> replacements) {
        if (replacements == null || replacements.isEmpty()) {
            return;
        }
        replaceTokensIn(scope, replacements);
    }

    private void replaceTokensIn(Object scope, Map<String, String> replacements) {
        if (replacements == null || replacements.isEmpty()) {
            return;
        }
        for (Object obj : getAllElements(scope, Text.class)) {
            Text text = (Text) obj;
            String value = text.getValue();
            if (value == null || !value.contains(TOKEN_PREFIX)) {
                continue;
            }
            for (Map.Entry<String, String> e : replacements.entrySet()) {
                if (value.contains(e.getKey())) {
                    value = value.replace(e.getKey(), e.getValue() == null ? "" : e.getValue());
                }
            }
            text.setValue(value);
        }
    }

    private List<Object> getAllElements(Object obj, Class<?> toSearch) {
        List<Object> result = new ArrayList<>();
        if (obj instanceof JAXBElement) {
            obj = ((JAXBElement<?>) obj).getValue();
        }
        if (obj.getClass().equals(toSearch)) {
            result.add(obj);
        } else if (obj instanceof ContentAccessor accessor) {
            for (Object child : accessor.getContent()) {
                result.addAll(getAllElements(child, toSearch));
            }
        }
        return result;
    }
}
