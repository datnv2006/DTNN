package com.fis.category.service.impl;

import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.function.Function;

/**
 * Đổi giá trị cột trả về từ native query (Oracle trả NUMBER = BigDecimal, DATE = Timestamp; trường động
 * {@code DOC_ATTR.VALUE} là chuỗi) sang kiểu Java của DTO. Giá trị không đổi được thì trả {@code null}.
 *
 * @since 22/10/2026
 */
final class PartnerValues {

    private PartnerValues() {
    }

    static String str(Object value) {
        if (value == null) {
            return null;
        }
        String s = value.toString().trim();
        return s.isEmpty() ? null : s;
    }

    static Long toLong(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        BigDecimal d = toDecimal(value);
        return d == null ? null : d.longValue();
    }

    static Integer toInt(Object value) {
        Long l = toLong(value);
        return l == null ? null : l.intValue();
    }

    static BigDecimal toDecimal(Object value) {
        if (value instanceof BigDecimal d) {
            return d;
        }
        if (value instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        String s = str(value);
        if (s == null) {
            return null;
        }
        try {
            return new BigDecimal(s.replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Nhận Timestamp/Date/LocalDate/LocalDateTime hoặc chuỗi bắt đầu bằng {@code yyyy-MM-dd}. */
    static LocalDate toDate(Object value) {
        if (value instanceof LocalDate d) {
            return d;
        }
        if (value instanceof LocalDateTime t) {
            return t.toLocalDate();
        }
        // Lớp ngày cũ của JDBC ghi đủ tên gói (không import) — Sonar java:S2143 báo theo import.
        if (value instanceof java.sql.Timestamp t) {
            return t.toLocalDateTime().toLocalDate();
        }
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        if (value instanceof java.util.Date d) {
            return new java.sql.Timestamp(d.getTime()).toLocalDateTime().toLocalDate();
        }
        String s = str(value);
        if (s == null || s.length() < 10) {
            return null;
        }
        try {
            return LocalDate.parse(s.substring(0, 10));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Năm hợp lệ của tham số đầu vào API. */
    static final int MIN_YEAR = 1900;
    static final int MAX_YEAR = 2100;

    /** Tham số ngày yyyy-MM-dd; sai định dạng hoặc năm ngoài [{@value #MIN_YEAR}, {@value #MAX_YEAR}] ⇒ 400. */
    static LocalDate parseDate(String value, MessageHelper messages) {
        try {
            LocalDate d = LocalDate.parse(value.trim());
            if (d.getYear() >= MIN_YEAR && d.getYear() <= MAX_YEAR) {
                return d;
            }
        } catch (DateTimeParseException e) {
            // rơi xuống báo lỗi chung bên dưới
        }
        throw new ValidationException(messages.getMessage("partner.date.invalid", value));
    }

    /** Tham số năm yyyy; không phải 4 chữ số hoặc ngoài [{@value #MIN_YEAR}, {@value #MAX_YEAR}] ⇒ 400. */
    static int parseYear(String value, MessageHelper messages) {
        String s = value.trim();
        if (s.matches("\\d{4}")) {
            int y = Integer.parseInt(s);
            if (y >= MIN_YEAR && y <= MAX_YEAR) {
                return y;
            }
        }
        throw new ValidationException(messages.getMessage("partner.year.invalid", value));
    }

    /** Giá trị đầu tiên đổi được (khác null) theo {@code converter}; không có thì {@code null}. */
    static <T> T first(Function<Object, T> converter, Object... values) {
        for (Object value : values) {
            T converted = converter.apply(value);
            if (converted != null) {
                return converted;
            }
        }
        return null;
    }

    /** Số lượng × đơn giá; thiếu một trong hai thì null. */
    static BigDecimal multiply(BigDecimal qty, BigDecimal price) {
        return qty == null || price == null ? null : qty.multiply(price);
    }
}
