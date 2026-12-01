package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants.TemplateFieldTransform;
import com.fis.configengine.dto.DocTemplateFieldConfigDto;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Biến đổi {@code JOIN:<dấu nối>} của mẫu in: gom mọi dòng một lưới vào MỘT placeholder đầu văn bản, thay vì nhân dòng
 * bảng — vd cột "Phương pháp xác định" của dòng ATTP liệt kê hồ sơ kèm theo nối bằng "; " (md PKTCL LUONG_THUC/02
 * dòng 144). Cú pháp xem {@link TemplateFieldTransform#JOIN}.
 */
final class DocTemplateGridJoin {

    /** Giá trị đã áp nhãn/biến đổi của một ô lưới — chính là cách in ô đó khi nhân dòng. */
    @FunctionalInterface
    interface CellResolver {
        String resolve(DocTemplateFieldConfigDto field, Integer rowNo, Map<String, String> rowData);
    }

    /** Placeholder trong mẫu dòng: {@code ${KEY}}. */
    private static final Pattern TOKEN = Pattern.compile("\\$\\{([^}]+)}");

    private DocTemplateGridJoin() {
    }

    /**
     * Mọi ô không-JOIN của lưới đều được mẫu dòng của ô JOIN tham chiếu — lưới chỉ để ghép. Bên Jasper không dựng
     * datasource cho lưới này (nếu không nó có thể bị chọn làm datasource chính của band chi tiết). Bên DOCX vẫn khai
     * lưới: bảng nào không chứa placeholder của nó thì không bị đụng tới.
     */
    static boolean onlyFeedsJoin(List<DocTemplateFieldConfigDto> gridFields) {
        Set<String> used = new HashSet<>();
        for (DocTemplateFieldConfigDto f : gridFields) {
            if (isJoin(f)) {
                used.addAll(referencedFields(f, gridFields).keySet());
            }
        }
        return !used.isEmpty() && gridFields.stream().filter(f -> !isJoin(f))
                .allMatch(f -> used.contains(bareKey(f.getPlaceholder())));
    }

    /** Dòng ánh xạ có bước {@code JOIN} / {@code JOIN:<dấu nối>} và nằm trong lưới. */
    static boolean isJoin(DocTemplateFieldConfigDto tf) {
        return tf.getGridKey() != null && !tf.getGridKey().isBlank() && separator(tf) != null;
    }

    /** Một bước (đã tách theo {@code +}) có phải {@code JOIN} / {@code JOIN:<dấu nối>}. */
    static boolean isJoinStep(String step) {
        String s = step.stripLeading();
        return s.startsWith(TemplateFieldTransform.JOIN_PREFIX) || TemplateFieldTransform.JOIN.equals(s.strip());
    }

    /** Dấu nối lấy nguyên văn sau {@code JOIN:} (giữ khoảng trắng); {@code null} = không có bước JOIN. */
    static String separator(DocTemplateFieldConfigDto tf) {
        String transform = tf.getTransform();
        if (transform == null || transform.isBlank()) {
            return null;
        }
        for (String step : transform.split("\\" + TemplateFieldTransform.COMBINE_SEPARATOR)) {
            if (!isJoinStep(step)) {
                continue;
            }
            String s = step.stripLeading();
            String sep = s.startsWith(TemplateFieldTransform.JOIN_PREFIX)
                    ? s.substring(TemplateFieldTransform.JOIN_PREFIX.length()) : "";
            return sep.isEmpty() ? TemplateFieldTransform.JOIN_DEFAULT_SEPARATOR : sep;
        }
        return null;
    }

    /**
     * @param gridFields mọi dòng ánh xạ của cùng lưới (kể cả các dòng JOIN — bị bỏ khi thay mẫu)
     * @param rowsMap    số dòng → khoá → giá trị; {@code null}/rỗng = lưới không có dòng
     */
    static String join(DocTemplateFieldConfigDto joinField, List<DocTemplateFieldConfigDto> gridFields,
                       Map<Integer, Map<String, String>> rowsMap, CellResolver resolver) {
        boolean byPattern = isBlank(joinField.getFieldKey());
        List<String> parts = new ArrayList<>();
        if (rowsMap != null) {
            List<Integer> rowNos = new ArrayList<>(rowsMap.keySet());
            rowNos.sort(null);
            // referencedFields đã trả rỗng khi không ghép theo mẫu (FIELD_KEY có giá trị)
            Map<String, DocTemplateFieldConfigDto> referenced = referencedFields(joinField, gridFields);
            for (Integer rowNo : rowNos) {
                Map<String, String> rowData = rowsMap.get(rowNo);
                String part = byPattern
                        ? fillPattern(joinField.getDefaultText(), referenced, rowNo, rowData, resolver)
                        : fieldPart(joinField, rowNo, rowData, resolver);
                if (!isBlank(part)) {
                    parts.add(part);
                }
            }
        }
        if (parts.isEmpty()) {
            // Ghép theo mẫu: DEFAULT_TEXT đã là mẫu dòng, không dùng làm chữ thay thế.
            return byPattern || joinField.getDefaultText() == null ? "" : joinField.getDefaultText();
        }
        return String.join(separator(joinField), parts);
    }

    private static String fieldPart(DocTemplateFieldConfigDto joinField, Integer rowNo, Map<String, String> rowData,
                                    CellResolver resolver) {
        return isBlank(rowData.get(joinField.getFieldKey())) ? null : resolver.resolve(joinField, rowNo, rowData);
    }

    /**
     * Dòng ánh xạ cùng lưới (không phải JOIN) được mẫu dòng nhắc tới, theo tên trần ({@code HS_SO}). PLACEHOLDER khai
     * có hay không có vỏ {@code ${}} đều khớp — như {@code DocxFillData.normalizeKey}.
     */
    static Map<String, DocTemplateFieldConfigDto> referencedFields(DocTemplateFieldConfigDto joinField,
                                                                   List<DocTemplateFieldConfigDto> gridFields) {
        String pattern = joinField.getDefaultText();
        if (!isBlank(joinField.getFieldKey()) || isBlank(pattern)) {
            return Map.of();
        }
        Set<String> tokens = new HashSet<>();
        Matcher m = TOKEN.matcher(pattern);
        while (m.find()) {
            tokens.add(m.group(1).trim());
        }
        Map<String, DocTemplateFieldConfigDto> result = new LinkedHashMap<>();
        for (DocTemplateFieldConfigDto f : gridFields) {
            String key = bareKey(f.getPlaceholder());
            if (f != joinField && !isJoin(f) && tokens.contains(key)) {
                result.putIfAbsent(key, f);
            }
        }
        return result;
    }

    /** Thay placeholder của dòng (một lượt, theo token); dòng mà mọi ô dữ liệu được nhắc tới đều trống → {@code null}. */
    private static String fillPattern(String pattern, Map<String, DocTemplateFieldConfigDto> referenced, Integer rowNo,
                                      Map<String, String> rowData, CellResolver resolver) {
        boolean hasData = referenced.values().stream()
                .anyMatch(f -> f.getFieldKey() != null && !isBlank(rowData.get(f.getFieldKey())));
        if (!hasData) {
            return null;
        }
        Matcher m = TOKEN.matcher(pattern);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            DocTemplateFieldConfigDto f = referenced.get(m.group(1).trim());
            String value = f == null ? m.group() : resolver.resolve(f, rowNo, rowData);
            m.appendReplacement(sb, Matcher.quoteReplacement(value == null ? "" : value));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** {@code ${HS_SO}} / {@code HS_SO} → {@code HS_SO}. */
    private static String bareKey(String placeholder) {
        return placeholder == null ? "" : DocTemplateRenderServiceImpl.jasperName(placeholder);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
