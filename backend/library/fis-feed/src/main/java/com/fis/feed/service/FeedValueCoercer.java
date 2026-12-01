package com.fis.feed.service;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Clob;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Ép giá trị về kiểu JSON theo spec §2: DOC theo {@code DOC_FIELD_KEY.DATA_TYPE} (NUMBER ⇒ số, DATE ⇒ {@code YYYY-MM-DD},
 * BOOLEAN ⇒ true/false), cột DB theo kiểu JDBC. Giữ nguyên ID nội bộ — không đổi sang mã. Giá trị không ép được
 * thì giữ NGUYÊN CHUỖI (không làm mất dữ liệu).
 */
public final class FeedValueCoercer {

    private static final Pattern ISO_DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}.*");
    private static final Set<String> TRUE_TEXT = Set.of("1", "true", "y", "yes");
    private static final Set<String> FALSE_TEXT = Set.of("0", "false", "n", "no");

    private FeedValueCoercer() {
    }

    /** Giá trị chuỗi của DOC_ATTR / DOC_GRID_ATTR / DOC_CONTENT / REPORT_INSTANCE_ATTR. */
    public static Object fromText(String text, String dataType) {
        if (text == null) {
            return null;
        }
        String type = dataType == null ? "" : dataType.toUpperCase(Locale.ROOT);
        return switch (type) {
            case "NUMBER" -> number(text);
            case "DATE" -> ISO_DATE.matcher(text.trim()).matches() ? text.trim().substring(0, 10) : text;
            case "BOOLEAN" -> bool(text);
            default -> text;
        };
    }

    /** Giá trị đọc thẳng từ cột bảng bằng JDBC. */
    public static Object fromDb(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal d) {
            return integralOrDecimal(d);
        }
        if (value instanceof Number n) {
            return n instanceof Double || n instanceof Float ? integralOrDecimal(BigDecimal.valueOf(n.doubleValue())) : n;
        }
        if (value instanceof Timestamp t) {
            return dateTime(t.toLocalDateTime());
        }
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate().toString();
        }
        if (value instanceof LocalDateTime t) {
            return dateTime(t);
        }
        if (value instanceof LocalDate d) {
            return d.toString();
        }
        if (value instanceof Clob c) {
            return clob(c);
        }
        if (value instanceof byte[]) {
            return null; // nhị phân không đi qua Kafka JSON
        }
        return value instanceof Boolean || value instanceof String ? value : String.valueOf(value);
    }

    /** {@code OffsetDateTime} theo múi giờ máy, dùng cho {@code ngay_cap_nhat_nguon}; không đọc được ⇒ null. */
    public static OffsetDateTime toOffset(Object value) {
        LocalDateTime t = null;
        if (value instanceof Timestamp ts) {
            t = ts.toLocalDateTime();
        } else if (value instanceof LocalDateTime l) {
            t = l;
        } else if (value instanceof java.util.Date d) {
            t = new Timestamp(d.getTime()).toLocalDateTime();
        }
        return t == null ? null : t.atZone(ZoneId.systemDefault()).toOffsetDateTime();
    }

    private static Object dateTime(LocalDateTime t) {
        return t.toLocalTime().toSecondOfDay() == 0 && t.getNano() == 0
                ? t.toLocalDate().toString()
                : t.atZone(ZoneId.systemDefault()).toOffsetDateTime().toString();
    }

    /** Chuỗi số dài hơn mức này không phải số liệu nghiệp vụ ⇒ giữ nguyên chuỗi, không phân tích. */
    static final int MAX_NUMBER_TEXT = 100;
    /** Số mũ/độ chính xác tối đa còn chuyển thành số (chặn {@code 1E999999999} làm treo toBigInteger). */
    static final int MAX_NUMBER_SCALE = 40;
    static final int MAX_NUMBER_PRECISION = 60;

    private static Object number(String text) {
        if (text.length() > MAX_NUMBER_TEXT) {
            return text;
        }
        try {
            BigDecimal d = new BigDecimal(text.trim());
            if (Math.abs(d.scale()) > MAX_NUMBER_SCALE || d.precision() > MAX_NUMBER_PRECISION) {
                return text; // D1: số mũ/độ dài bất thường — gửi nguyên chuỗi, không dựng số khổng lồ
            }
            return integralOrDecimal(d);
        } catch (NumberFormatException e) {
            return text;
        }
    }

    /** Số nguyên ⇒ Long (BigInteger nếu quá lớn) để Jackson không ghi dạng khoa học như 1E+3. */
    private static Object integralOrDecimal(BigDecimal d) {
        BigDecimal stripped = d.stripTrailingZeros();
        if (stripped.scale() < -MAX_NUMBER_SCALE) {
            return stripped; // không toBigInteger() số mũ lớn
        }
        if (stripped.scale() <= 0) {
            BigInteger bi = stripped.toBigInteger();
            return bi.bitLength() < 64 ? (Object) bi.longValue() : bi;
        }
        return stripped;
    }

    private static Object bool(String text) {
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (TRUE_TEXT.contains(t)) {
            return Boolean.TRUE;
        }
        return FALSE_TEXT.contains(t) ? Boolean.FALSE : text;
    }

    private static String clob(Clob c) {
        try {
            return c.getSubString(1, (int) c.length());
        } catch (SQLException e) {
            return null;
        }
    }
}
