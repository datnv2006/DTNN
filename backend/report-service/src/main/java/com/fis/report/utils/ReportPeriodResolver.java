package com.fis.report.utils;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves the reporting-period metadata from the report's dynamic parameters. */
public final class ReportPeriodResolver {

    private static final Pattern MONTH_AND_YEAR = Pattern.compile("^(\\d{1,2})[/.-](\\d{4})$");
    private static final Pattern YEAR_AND_MONTH = Pattern.compile("^(\\d{4})[/.-](\\d{1,2})$");
    private static final Pattern QUARTER_AND_YEAR = Pattern.compile("^Q?(\\d)[/.-](\\d{4})$");
    private static final Pattern YEAR_AND_QUARTER = Pattern.compile("^(\\d{4})[/.-]Q?(\\d)$");
    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("d/M/uuuu"),
            DateTimeFormatter.ofPattern("d-M-uuuu")
    };

    private ReportPeriodResolver() {
    }

    public static ReportPeriod resolve(Map<String, Object> params) {
        String periodType = resolvePeriodType(params);
        return new ReportPeriod(periodType, resolveTime(periodType, params));
    }

    private static String resolvePeriodType(Map<String, Object> params) {
        String value = stringValue(find(params, "CHUKYBC", "PERIOD_TYPE"));
        if (value == null) {
            return null;
        }
        String normalized = normalize(value);
        if (normalized.equals("T") || normalized.startsWith("THANG")) {
            return "T";
        }
        if (normalized.equals("Q") || normalized.startsWith("QUY") || normalized.startsWith("QUARTER")) {
            return "Q";
        }
        if (normalized.equals("N") || normalized.startsWith("NAM") || normalized.startsWith("YEAR")) {
            return "N";
        }
        return null;
    }

    private static LocalDate resolveTime(String periodType, Map<String, Object> params) {
        if (periodType == null || params == null || params.isEmpty()) {
            return null;
        }

        Object direct = find(params, "TIME", "PERIOD_TIME", "KY_BAO_CAO", "PERIOD");
        LocalDate parsedDirect = parsePeriod(periodType, stringValue(direct));
        if (parsedDirect != null) {
            return parsedDirect;
        }

        Object yearValue = find(params, "NAM", "YEAR");
        Integer year = parseInteger(yearValue);
        if ("N".equals(periodType)) {
            return year == null ? parsePeriod("N", stringValue(direct)) : startOf(year, 1);
        }

        String component = "T".equals(periodType) ? "THANG" : "QUY";
        Object componentValue = find(params,
                component,
                "T".equals(periodType) ? "MONTH" : "QUARTER");
        LocalDate parsedComponent = parsePeriod(periodType, stringValue(componentValue));
        if (parsedComponent != null && (year == null || parsedComponent.getYear() == year)) {
            return parsedComponent;
        }
        if (year == null) {
            return null;
        }

        Integer index = parseInteger(componentValue);
        if (index == null) {
            return null;
        }
        return startOf(year, "T".equals(periodType) ? index : (index - 1) * 3 + 1);
    }

    private static LocalDate parsePeriod(String periodType, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim().toUpperCase();
        return switch (periodType) {
            case "N" -> parseAnnualPeriod(text);
            case "T" -> parseMonthlyPeriod(text);
            case "Q" -> parseQuarterlyPeriod(text);
            default -> null;
        };
    }

    private static LocalDate parseAnnualPeriod(String text) {
        Integer year = parseInteger(text);
        if (year != null) {
            return startOf(year, 1);
        }
        LocalDate date = parseDate(text);
        return date == null ? null : startOf(date.getYear(), 1);
    }

    private static LocalDate parseMonthlyPeriod(String text) {
        Matcher monthYear = MONTH_AND_YEAR.matcher(text);
        if (monthYear.matches()) {
            return startOf(parseInt(monthYear.group(2)), parseInt(monthYear.group(1)));
        }
        Matcher yearMonth = YEAR_AND_MONTH.matcher(text);
        if (yearMonth.matches()) {
            return startOf(parseInt(yearMonth.group(1)), parseInt(yearMonth.group(2)));
        }
        LocalDate date = parseDate(text);
        return date == null ? null : startOf(date.getYear(), date.getMonthValue());
    }

    private static LocalDate parseQuarterlyPeriod(String text) {
        Matcher quarterYear = QUARTER_AND_YEAR.matcher(text);
        if (quarterYear.matches()) {
            return startOf(parseInt(quarterYear.group(2)), quarterStartMonth(parseInt(quarterYear.group(1))));
        }
        Matcher yearQuarter = YEAR_AND_QUARTER.matcher(text);
        if (yearQuarter.matches()) {
            return startOf(parseInt(yearQuarter.group(1)), quarterStartMonth(parseInt(yearQuarter.group(2))));
        }
        LocalDate date = parseDate(text);
        return date == null ? null : startOf(date.getYear(), quarterOfMonthStart(date.getMonthValue()));
    }

    private static int quarterStartMonth(int quarter) {
        return (quarter - 1) * 3 + 1;
    }

    private static int quarterOfMonthStart(int month) {
        return ((month - 1) / 3) * 3 + 1;
    }

    private static LocalDate parseDate(String value) {
        for (DateTimeFormatter formatter : DATE_FORMATS) {
            try {
                return LocalDate.parse(value, formatter);
            } catch (DateTimeParseException ignored) {
                // Try the next supported format.
            }
        }
        try {
            return LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME).toLocalDate();
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static Object find(Map<String, Object> params, String... names) {
        if (params == null) {
            return null;
        }
        for (String name : names) {
            String expected = normalize(name);
            for (Map.Entry<String, Object> entry : params.entrySet()) {
                String key = normalize(entry.getKey());
                if (key.equals(expected) || key.endsWith(expected)) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    private static Integer parseInteger(Object value) {
        String text = stringValue(value);
        if (text == null || !text.trim().matches("\\d{1,4}")) {
            return null;
        }
        return Integer.valueOf(text.trim());
    }

    private static int parseInt(String value) {
        return Integer.parseInt(value);
    }

    private static LocalDate startOf(int year, int month) {
        try {
            return LocalDate.of(year, month, 1);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^A-Za-z0-9]", "")
                .toUpperCase();
    }

    public record ReportPeriod(String periodType, LocalDate time) {

        private static final String[] ROMAN_QUARTERS = {"I", "II", "III", "IV"};

        /** Nhãn kỳ trong thông báo: "Tháng 09/2026", "Quý IV/2025", "Năm 2025"; thiếu kỳ hoặc thời gian thì rỗng. */
        public String label() {
            if (periodType == null || time == null) {
                return "";
            }
            return switch (periodType) {
                case "T" -> String.format("Tháng %02d/%d", time.getMonthValue(), time.getYear());
                case "Q" -> "Quý " + ROMAN_QUARTERS[(time.getMonthValue() - 1) / 3] + "/" + time.getYear();
                case "N" -> "Năm " + time.getYear();
                default -> "";
            };
        }

        /** Ngày đầu kỳ (đầu tháng / đầu quý / 01/01); thiếu kỳ hoặc thời gian thì {@code null}. */
        public LocalDate start() {
            if (periodType == null || time == null) {
                return null;
            }
            return switch (periodType) {
                case "T" -> time.withDayOfMonth(1);
                case "Q" -> LocalDate.of(time.getYear(), (time.getMonthValue() - 1) / 3 * 3 + 1, 1);
                case "N" -> LocalDate.of(time.getYear(), Month.JANUARY, 1);
                default -> null;
            };
        }

        /** Ngày cuối kỳ (cuối tháng / cuối quý / 31/12); thiếu kỳ hoặc thời gian thì {@code null}. */
        public LocalDate end() {
            LocalDate start = start();
            if (start == null) {
                return null;
            }
            return switch (periodType) {
                case "T" -> start.plusMonths(1).minusDays(1);
                case "Q" -> start.plusMonths(3).minusDays(1);
                default -> start.plusYears(1).minusDays(1);
            };
        }
    }
}
