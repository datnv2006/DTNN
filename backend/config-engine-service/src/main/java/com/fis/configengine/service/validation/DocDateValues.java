package com.fis.configengine.service.validation;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * So sánh giá trị ô {@code DATA_TYPE = DATE} khi kiểm luật MIN / MAX / COMPARE. Ô ngày lưu {@code yyyy-MM-dd}; ô ngày giờ
 * (widget {@code DATETIME}) lưu {@code yyyy-MM-ddTHH:mm}; ô cũ gõ tay có thể là {@code dd/MM/yyyy[ HH:mm]} — nhận cả ba
 * (cùng các dạng {@code parseDateTimeValue} bên FE đọc được). Một bên chỉ có ngày ⇒ so theo NGÀY (vd Ngày giờ ≤ hôm
 * nay); cả hai có giờ ⇒ so cả giờ (vd Kết thúc ≥ Bắt đầu). Không đọc được ⇒ {@link InvalidDateException} để caller
 * báo lỗi nhập liệu (400) thay vì {@code DateTimeParseException} lọt ra thành 500.
 */
final class DocDateValues {

    // ISO tách 2 vế (ngày, giờ) để mỗi regex đủ đơn giản; vế giờ nối sau ký tự 'T' hoặc khoảng trắng.
    private static final Pattern ISO_DATE = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})");
    private static final Pattern ISO_TIME = Pattern.compile("(\\d{2}):(\\d{2})(?::(\\d{2})(?:\\.\\d+)?)?");
    private static final int ISO_DATE_LENGTH = 10;
    private static final Pattern VN = Pattern.compile("^(\\d{2})/(\\d{2})/(\\d{4})(?:\\s+(\\d{2}):(\\d{2})(?::(\\d{2}))?)?$");

    private DocDateValues() {
    }

    /** Giá trị đã tách: {@code time = false} khi chuỗi chỉ có ngày. */
    record DateValue(LocalDateTime at, boolean time) {
    }

    static int compare(String a, String b) {
        DateValue x = parse(a);
        DateValue y = parse(b);
        if (x.time() && y.time()) {
            return x.at().compareTo(y.at());
        }
        return x.at().toLocalDate().compareTo(y.at().toLocalDate());
    }

    static DateValue parse(String raw) {
        String text = raw == null ? "" : raw.trim();
        Matcher vn = VN.matcher(text);
        try {
            DateValue iso = parseIso(text);
            if (iso != null) {
                return iso;
            }
            if (vn.matches()) {
                return of(vn.group(3), vn.group(2), vn.group(1), vn.group(4), vn.group(5), vn.group(6));
            }
        } catch (DateTimeException e) {
            // ngày không có thật (31/02) — rơi xuống báo sai định dạng
        }
        throw new InvalidDateException(text);
    }

    /**
     * Đọc chuỗi ISO ({@code yyyy-MM-dd[(T| )HH:mm[:ss[.fff]]]}); null nếu không đúng dạng ISO (để thử dạng dd/MM/yyyy).
     * Ngày không có thật (31/02) ném {@link DateTimeException} như trước.
     */
    private static DateValue parseIso(String text) {
        if (text.length() < ISO_DATE_LENGTH) {
            return null;
        }
        Matcher date = ISO_DATE.matcher(text.substring(0, ISO_DATE_LENGTH));
        if (!date.matches()) {
            return null;
        }
        String rest = text.substring(ISO_DATE_LENGTH);
        if (rest.isEmpty()) {
            return of(date.group(1), date.group(2), date.group(3), null, null, null);
        }
        char sep = rest.charAt(0);
        Matcher time = ISO_TIME.matcher(rest.substring(1));
        if ((sep != 'T' && sep != ' ') || !time.matches()) {
            return null;
        }
        return of(date.group(1), date.group(2), date.group(3), time.group(1), time.group(2), time.group(3));
    }

    private static DateValue of(String y, String m, String d, String hh, String mm, String ss) {
        LocalDate date = LocalDate.of(Integer.parseInt(y), Integer.parseInt(m), Integer.parseInt(d));
        if (hh == null) {
            return new DateValue(date.atStartOfDay(), false);
        }
        return new DateValue(date.atTime(Integer.parseInt(hh), Integer.parseInt(mm), ss == null ? 0 : Integer.parseInt(ss)),
                true);
    }

    /** Giá trị ô ngày không đọc được. */
    static final class InvalidDateException extends RuntimeException {
        private final String value;

        InvalidDateException(String value) {
            super("Giá trị ngày không đúng định dạng: " + value);
            this.value = value;
        }

        String getValue() {
            return value;
        }
    }
}
