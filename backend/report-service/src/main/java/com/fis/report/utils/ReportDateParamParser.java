package com.fis.report.utils;

import java.text.ParsePosition;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Month;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalQueries;
import java.util.Objects;

/**
 * Đọc tham số báo cáo kiểu {@code Date} từ chuỗi người dùng nhập, theo mẫu khai ở {@code REPORT_PARAMETER.FORMAT}.
 *
 * <p>Thay {@code SimpleDateFormat} (mặc định lenient) nên giữ đúng các hành vi cũ mà form đang dựa vào:
 * ngày/tháng 1 chữ số ({@code 5/1/2026} với mẫu {@code dd/MM/yyyy}), bỏ qua phần thừa phía sau
 * ({@code 05/01/2026 10:30} với mẫu chỉ có ngày), ngày tràn thì cộng dồn ({@code 32/01} → {@code 01/02}),
 * thiếu giờ thì lấy 00:00 theo múi giờ hệ thống, thiếu ngày/tháng ({@code MM/yyyy}, {@code yyyy}) thì lấy 1,
 * {@code hh}/{@code KK} không kèm {@code a} thì coi là sáng (AM), có offset ({@code X}/{@code Z}) thì theo offset đó.</p>
 *
 * <p>Trả {@link java.util.Date} vì đây là kiểu tham số Jasper nhận — chỉ dùng ở biên đó.</p>
 */
public final class ReportDateParamParser {

    public static final String DEFAULT_PATTERN = "dd/MM/yyyy";

    private ReportDateParamParser() {
    }

    /**
     * @param text    chuỗi ngày (đã trim, khác rỗng)
     * @param pattern mẫu kiểu {@code SimpleDateFormat}/{@code DateTimeFormatter}; rỗng thì {@value #DEFAULT_PATTERN}
     * @throws DateTimeParseException chuỗi không khớp mẫu hoặc không có phần ngày
     * @throws IllegalArgumentException mẫu không hợp lệ
     */
    public static java.util.Date parse(String text, String pattern) {
        String p = pattern == null || pattern.isBlank() ? DEFAULT_PATTERN : pattern;
        String letters = p.replaceAll("'[^']*'", ""); // bỏ phần chữ trong '...' trước khi dò ký hiệu
        DateTimeFormatterBuilder builder = new DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .parseLenient()
                .appendPattern(p);
        if ((letters.indexOf('h') >= 0 || letters.indexOf('K') >= 0) && letters.indexOf('a') < 0) {
            builder.parseDefaulting(ChronoField.AMPM_OF_DAY, 0); // SimpleDateFormat: không có 'a' thì là AM
        }
        DateTimeFormatter formatter = builder.toFormatter().withResolverStyle(ResolverStyle.LENIENT);
        TemporalAccessor parsed = formatter.parse(text, new ParsePosition(0));
        LocalDate date = parsed.query(TemporalQueries.localDate());
        if (date == null && parsed.isSupported(ChronoField.YEAR)) {
            long month = parsed.isSupported(ChronoField.MONTH_OF_YEAR) ? parsed.getLong(ChronoField.MONTH_OF_YEAR) : 1;
            date = LocalDate.of(Math.toIntExact(parsed.getLong(ChronoField.YEAR)), Month.JANUARY, 1).plusMonths(month - 1);
        }
        if (date == null) {
            throw new DateTimeParseException("Thiếu phần ngày", text, 0);
        }
        LocalTime time = parsed.query(TemporalQueries.localTime());
        ZoneId zone = Objects.requireNonNullElse(parsed.query(TemporalQueries.zone()), ZoneId.systemDefault());
        return java.util.Date.from(date.atTime(time == null ? LocalTime.MIDNIGHT : time).atZone(zone).toInstant());
    }
}
