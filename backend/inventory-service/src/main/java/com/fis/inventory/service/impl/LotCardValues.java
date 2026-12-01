package com.fis.inventory.service.impl;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.regex.Pattern;

/** Đọc giá trị cột native SQL / ô DOC_ATTR (chuỗi) của Thẻ lô hàng — chuỗi không đúng dạng số/ngày thì trả {@code null}. */
final class LotCardValues {

    private static final Pattern NUMBER = Pattern.compile("^\\s*\\d+([.,]\\d+)?\\s*$");
    private static final Pattern ID = Pattern.compile("^\\s*\\d{1,18}\\s*$");

    private LotCardValues() {
    }

    static Long id(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        String text = Objects.toString(value, null);
        return text != null && ID.matcher(text).matches() ? Long.parseLong(text.trim()) : null;
    }

    static BigDecimal decimal(Object value) {
        if (value instanceof BigDecimal d) {
            return d;
        }
        if (value instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        String text = Objects.toString(value, null);
        return text != null && NUMBER.matcher(text).matches() ? new BigDecimal(text.trim().replace(',', '.')) : null;
    }

    static String text(Object value) {
        return value == null ? null : value.toString();
    }

    static LocalDate date(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime().toLocalDate();
        }
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        if (value instanceof LocalDateTime d) {
            return d.toLocalDate();
        }
        if (value instanceof LocalDate d) {
            return d;
        }
        return value == null ? null : LocalDate.parse(value.toString().substring(0, 10));
    }
}
