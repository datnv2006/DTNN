package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.Column;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.PropertyAccessorFactory;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.Temporal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Đồng bộ giá trị khoá {@code DOC_FIELD_KEY.STORAGE=HEADER} giữa {@code attrs} (DOC_ATTR) và cột DOC_HEADER cùng tên.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocHeaderAttrSync {

    private static final String STORAGE_HEADER = "HEADER";

    /** Cột hệ thống: chỉ ghi qua luồng tạo / gửi duyệt / phê duyệt, không nhận từ form. */
    private static final Set<String> PROTECTED_COLUMNS = Set.of(
            "DOC_HEADER_ID", "DIRECTION", "DOC_TYPE_CODE", "APPROVAL_STATUS", "APPROVED_DATE",
            "SIGN_SUBMIT_MODE", "EXT_APPROVAL_NO", "EXT_APPROVAL_DATE", "EXT_SOURCE_REF", "EXT_FETCHED_AT",
            "PROCESS_KEY", "PROCESS_INSTANCE_ID", "STATUS",
            "CREATED_BY", "CREATED_AT", "UPDATED_BY", "UPDATED_AT");

    /**
     * Khoá lưu ở DOC_ATTR (STORAGE=ATTR) nhưng đầu phiếu cũng cần cột cùng tên — chép giá trị sang cột khi lưu, GIỮ
     * nguyên DOC_ATTR (chỗ đọc attrs không gãy). Không theo loại chứng từ.
     */
    private static final Set<String> MIRRORED_ATTR_KEYS = Set.of("DOC_DATE");

    /** Tên cột DOC_HEADER. */
    private static final Map<String, Field> COLUMNS = columns();

    private final DocFieldKeyRepository docFieldKeyRepository;
    private final MessageHelper messageHelper;

    /** Giá trị khác null của DOC_HEADER theo tên cột; ngày trả dạng ISO {@code yyyy-MM-dd}. */
    public static Map<String, Object> headerValues(DocHeader header) {
        Map<String, Object> result = new HashMap<>();
        if (header == null) {
            return result;
        }
        COLUMNS.forEach((column, field) -> {
            Object value = PropertyAccessorFactory.forBeanPropertyAccess(header).getPropertyValue(field.getName());
            if (value != null) {
                result.put(column, value instanceof Temporal ? value.toString() : value);
            }
        });
        return result;
    }

    /**
     * Sức chứa (theo {@code @Column(length)}) của cột chữ DOC_HEADER cùng tên khoá; {@code null} khi không có cột đó, cột
     * không phải chữ, cột CLOB ({@code @Lob}), hoặc là cột hệ thống (không nhận từ form).
     */
    public static Integer stringColumnLength(String fieldKey) {
        if (fieldKey == null) {
            return null;
        }
        String name = fieldKey.toUpperCase(Locale.ROOT);
        Field field = COLUMNS.get(name);
        if (field == null || field.getType() != String.class || PROTECTED_COLUMNS.contains(name)
                || field.isAnnotationPresent(jakarta.persistence.Lob.class)) {
            return null;
        }
        Column column = field.getAnnotation(Column.class);
        return column == null || column.length() <= 0 ? null : column.length();
    }

    /**
     * Ghi khoá HEADER có trong {@code attrs} vào {@code target} (DocHeader hoặc DocHeaderDto — cùng tên field).
     * Khoá không gửi thì giữ nguyên; ô rỗng ở cột NOT NULL (vd DOC_NO) bị bỏ qua.
     */
    public void applyToHeader(Map<String, String> attrs, Object target) {
        BeanWrapper wrapper = PropertyAccessorFactory.forBeanPropertyAccess(target);
        headerKeysIn(attrs, false).forEach((fieldKey, field) -> {
            if (!wrapper.isWritableProperty(field.getName())) {
                return;
            }
            String raw = attrs.get(fieldKey);
            boolean blank = raw == null || raw.isBlank();
            Column column = field.getAnnotation(Column.class);
            if (blank && column != null && !column.nullable()) {
                return;
            }
            wrapper.setPropertyValue(field.getName(), blank ? null : convert(raw.trim(), field.getType(), fieldKey));
        });
    }

    /**
     * Chép khoá {@link #MIRRORED_ATTR_KEYS} có trong {@code attrs} sang cột DOC_HEADER cùng tên của {@code target}. Khoá
     * không gửi ⇒ giữ nguyên cột; gửi rỗng ⇒ xoá. Cột chỉ là BẢN SAO (DOC_ATTR vẫn là nguồn): nhận {@code yyyy-MM-dd[…]} và
     * {@code dd/MM/yyyy}; giá trị không phải ngày hợp lệ (vd {@code 31/02/2026}) ⇒ bỏ qua cột + WARN, KHÔNG chặn lưu.
     */
    public void mirrorAttrsToColumns(Map<String, String> attrs, Object target) {
        if (attrs == null || attrs.isEmpty()) {
            return;
        }
        BeanWrapper wrapper = PropertyAccessorFactory.forBeanPropertyAccess(target);
        for (String key : MIRRORED_ATTR_KEYS) {
            mirrorAttr(wrapper, attrs, key);
        }
    }

    private void mirrorAttr(BeanWrapper wrapper, Map<String, String> attrs, String key) {
        Field field = COLUMNS.get(key);
        if (field == null || !attrs.containsKey(key) || !wrapper.isWritableProperty(field.getName())) {
            return;
        }
        String raw = attrs.get(key);
        if (raw == null || raw.isBlank()) {
            wrapper.setPropertyValue(field.getName(), null);
            return;
        }
        LocalDate date = lenientDate(raw.trim());
        if (date == null) {
            log.warn("Khoá {} có giá trị không phải ngày hợp lệ '{}' — không chép sang cột DOC_HEADER, giữ ở DOC_ATTR", key, raw);
            return;
        }
        wrapper.setPropertyValue(field.getName(), date);
    }

    private static final java.util.regex.Pattern ISO_DATE = java.util.regex.Pattern.compile("^(\\d{4}-\\d{2}-\\d{2})(?:[T ].*+)?+$");
    private static final java.time.format.DateTimeFormatter VN_DATE = java.time.format.DateTimeFormatter
            .ofPattern("dd/MM/uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT);

    /** yyyy-MM-dd (kèm giờ thì cắt) hoặc dd/MM/yyyy; không hợp lệ ⇒ null. */
    private static LocalDate lenientDate(String value) {
        try {
            var iso = ISO_DATE.matcher(value);
            if (iso.matches()) {
                return LocalDate.parse(iso.group(1));
            }
            return LocalDate.parse(value, VN_DATE);
        } catch (java.time.format.DateTimeParseException e) {
            return null;
        }
    }

    /**
     * Khoá HEADER trong {@code attrs} lấy lại theo giá trị của {@code source} (vd số hiệu tự sinh), để DOC_ATTR
     * — nơi kiểm tra trường động đọc — luôn khớp DOC_HEADER. {@code includeProtected}: đè cả khoá cột hệ thống.
     */
    public Map<String, String> syncFromHeader(Map<String, String> attrs, Object source, boolean includeProtected) {
        if (attrs == null) {
            return null; // NOSONAR java:S1168
        }
        Map<String, String> result = new LinkedHashMap<>(attrs);
        BeanWrapper wrapper = PropertyAccessorFactory.forBeanPropertyAccess(source);
        headerKeysIn(attrs, includeProtected).forEach((fieldKey, field) -> {
            if (wrapper.isReadableProperty(field.getName())) {
                result.put(fieldKey, toAttrValue(wrapper.getPropertyValue(field.getName())));
            }
        });
        return result;
    }

    private static String toAttrValue(Object value) {
        if (value == null) {
            return "";
        }
        return value instanceof BigDecimal bd ? bd.toPlainString() : value.toString();
    }

    /** Khoá trong {@code attrs} có STORAGE=HEADER và trùng tên một cột DOC_HEADER → field Java của cột đó. */
    private Map<String, Field> headerKeysIn(Map<String, String> attrs, boolean includeProtected) {
        Map<String, Field> result = new LinkedHashMap<>();
        if (attrs == null || attrs.isEmpty()) {
            return result;
        }
        for (DocFieldKey key : docFieldKeyRepository.findByFieldKeyIn(attrs.keySet())) {
            if (STORAGE_HEADER.equalsIgnoreCase(key.getStorage()) && attrs.containsKey(key.getFieldKey())) {
                putHeaderColumn(result, key.getFieldKey(), includeProtected);
            }
        }
        return result;
    }

    private static void putHeaderColumn(Map<String, Field> result, String fieldKey, boolean includeProtected) {
        String column = fieldKey.toUpperCase(Locale.ROOT);
        Field field = COLUMNS.get(column);
        if (field == null) {
            log.warn("Khoá {} khai STORAGE=HEADER nhưng DOC_HEADER không có cột này — chỉ lưu ở DOC_ATTR", fieldKey);
            return;
        }
        if (includeProtected || !PROTECTED_COLUMNS.contains(column)) {
            result.put(fieldKey, field);
        }
    }

    private Object convert(String value, Class<?> type, String fieldKey) {
        try {
            if (type == String.class) {
                return value;
            }
            if (type == Integer.class) {
                return Integer.valueOf(value);
            }
            if (type == Long.class) {
                return Long.valueOf(value);
            }
            if (type == BigDecimal.class) {
                return new BigDecimal(value);
            }
            if (type == LocalDate.class) {
                return LocalDate.parse(value.length() > 10 ? value.substring(0, 10) : value);
            }
            if (type == LocalDateTime.class) {
                return LocalDateTime.parse(value);
            }
        } catch (RuntimeException e) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.headerAttr.invalid", fieldKey));
        }
        throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.headerAttr.invalid", fieldKey));
    }

    private static Map<String, Field> columns() {
        Map<String, Field> result = new HashMap<>();
        for (Field field : DocHeader.class.getDeclaredFields()) {
            Column column = field.getAnnotation(Column.class);
            if (column != null && !column.name().isBlank()) {
                result.put(column.name().toUpperCase(Locale.ROOT), field);
            }
        }
        return Map.copyOf(result);
    }
}
