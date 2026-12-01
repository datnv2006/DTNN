package com.fis.configengine.service.validation;

import com.fis.configengine.constants.AppConstants.FieldDataType;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocGridAttr;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.service.impl.DocHeaderAttrSync;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.Column;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Kiểm "hình dạng" giá trị client gửi TRƯỚC mọi bước tính toán / ghi DB của form động — áp chung mọi loại chứng từ, mọi
 * trường đầu form và mọi ô lưới, không khai luật:
 * <ul>
 *   <li>Ô {@code DATA_TYPE = NUMBER} phải là số — "abc" báo câu nghiệp vụ nêu đúng ô, không để lộ thông điệp
 *       {@code NumberFormatException} của Java (lỗi D-7, T-107).</li>
 *   <li>Độ dài không vượt sức chứa cột lưu: {@code DOC_ATTR.VALUE} / {@code DOC_GRID_ATTR.VALUE} (NVARCHAR2 — đếm ký tự),
 *       cột {@code DOC_HEADER} cùng tên của khoá {@code STORAGE=HEADER} (VARCHAR2 BYTE — đếm byte UTF-8). Độ dài đọc từ
 *       {@code @Column(length)} của entity, không viết số cứng. Khoá {@code STORAGE=CONTENT} (CLOB) không giới hạn. Trước
 *       đây vượt sức chứa thì Oracle trả ORA-12899 ⇒ HTTP 500 (lỗi D-1).</li>
 * </ul>
 * Khi sửa: giá trị KHÔNG đổi so với bản đã lưu thì bỏ qua — dữ liệu cũ (nhập trước khi có kiểm này) không chặn việc sửa ô khác.
 */
@Component
@RequiredArgsConstructor
public class DocValueShapeGuard {

    private static final String STORAGE_HEADER = "HEADER";
    private static final String STORAGE_CONTENT = "CONTENT";
    private static final int ATTR_VALUE_LENGTH = columnLength(DocAttr.class, "value");
    private static final int GRID_VALUE_LENGTH = columnLength(DocGridAttr.class, "value");

    private final DocFieldKeyRepository fieldKeyRepository;
    private final MessageHelper messageHelper;

    /**
     * @param storedAttrs giá trị đã lưu (sửa) — rỗng khi tạo mới
     * @param storedGrids dòng lưới đã lưu (sửa) — rỗng khi tạo mới
     */
    public void check(DocTypeConfigDto config, Map<String, String> attrs, Map<String, List<Map<String, String>>> grids,
                      Map<String, String> storedAttrs, Map<String, List<Map<String, String>>> storedGrids) {
        Map<String, String> dataTypes = config.getDataTypeByFieldKey() == null ? Map.of() : config.getDataTypeByFieldKey();
        Map<String, String> stored = storedAttrs == null ? Map.of() : storedAttrs;
        if (attrs != null && !attrs.isEmpty()) {
            Map<String, String> storageByKey = storageOf(attrs.keySet());
            attrs.forEach((key, value) -> {
                if (key != null && !isBlank(value) && !Objects.equals(value, stored.get(key))) {
                    String label = config.fieldLabel(key);
                    requireNumber(dataTypes.get(key), label, value);
                    requireHeaderValueFits(storageByKey.get(key), key, label, value);
                }
            });
        }
        if (grids == null) {
            return;
        }
        grids.forEach((gridKey, rows) -> checkGrid(config, dataTypes, gridKey, rows,
                storedGrids == null ? null : storedGrids.get(gridKey)));
    }

    private void checkGrid(DocTypeConfigDto config, Map<String, String> dataTypes, String gridKey,
                           List<Map<String, String>> rows, List<Map<String, String>> storedRows) {
        if (rows == null) {
            return;
        }
        Set<String> storedCells = storedCells(storedRows);
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> row = rows.get(i);
            if (row == null) {
                continue;
            }
            for (Map.Entry<String, String> cell : row.entrySet()) {
                String value = cell.getValue();
                if (cell.getKey() == null || isBlank(value) || storedCells.contains(cell.getKey() + '\u0000' + value)) {
                    continue;
                }
                String label = config.fieldLabel(cell.getKey()) + " (bảng " + config.gridName(gridKey) + ", dòng " + (i + 1) + ")";
                requireNumber(dataTypes.get(cell.getKey()), label, value);
                requireCharsFit(label, value, GRID_VALUE_LENGTH);
            }
        }
    }

    private void requireNumber(String dataType, String label, String value) {
        if (FieldDataType.NUMBER.equalsIgnoreCase(dataType) && !isNumber(value)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.value.notNumber",
                    label, shorten(value)));
        }
    }

    /** Khoá HEADER: cột DOC_HEADER (BYTE); CONTENT: CLOB, không giới hạn; còn lại: DOC_ATTR.VALUE (ký tự). */
    private void requireHeaderValueFits(String storage, String key, String label, String value) {
        if (STORAGE_CONTENT.equalsIgnoreCase(storage)) {
            return;
        }
        Integer headerBytes = STORAGE_HEADER.equalsIgnoreCase(storage) ? DocHeaderAttrSync.stringColumnLength(key) : null;
        if (headerBytes == null) {
            requireCharsFit(label, value, ATTR_VALUE_LENGTH);
            return;
        }
        int bytes = value.trim().getBytes(StandardCharsets.UTF_8).length;
        if (bytes > headerBytes) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.value.tooLongBytes",
                    label, String.valueOf(headerBytes), String.valueOf(bytes)));
        }
    }

    private void requireCharsFit(String label, String value, int max) {
        if (max > 0 && value.length() > max) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.value.tooLong",
                    label, String.valueOf(max), String.valueOf(value.length())));
        }
    }

    private Map<String, String> storageOf(Set<String> keys) {
        Map<String, String> result = new HashMap<>();
        for (DocFieldKey k : fieldKeyRepository.findByFieldKeyIn(keys)) {
            result.put(k.getFieldKey(), k.getStorage() == null ? null : k.getStorage().toUpperCase(Locale.ROOT));
        }
        return result;
    }

    private static Set<String> storedCells(List<Map<String, String>> rows) {
        Set<String> cells = new HashSet<>();
        if (rows != null) {
            rows.stream().filter(Objects::nonNull).forEach(r -> r.forEach((k, v) -> cells.add(k + '\u0000' + v)));
        }
        return cells;
    }

    /** Cùng cách hiểu số của bộ tính công thức dòng ({@code DocRowFormula}): bỏ khoảng trắng hai đầu và dấu phẩy nghìn. */
    static boolean isNumber(String value) {
        try {
            new BigDecimal(value.trim().replace(",", ""));
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String shorten(String value) {
        String v = value.trim();
        return v.length() > 50 ? v.substring(0, 50) + "…" : v;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static int columnLength(Class<?> entity, String field) {
        try {
            Column column = entity.getDeclaredField(field).getAnnotation(Column.class);
            return column == null ? 0 : column.length();
        } catch (NoSuchFieldException e) {
            return 0;
        }
    }
}
