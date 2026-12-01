package com.fis.report.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.report.entity.ReportInstance;
import com.fis.report.entity.ReportParameter;
import jakarta.validation.ValidationException;

import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Date;
import java.util.List;
import java.util.Map;

/** Declarative report parameter rules. Legacy scriptOnChange target lists remain supported by the UI. */
public final class ReportParameterRules {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String REPORT_VIEW = "reportView";
    private ReportParameterRules() { }

    public static JsonNode of(ReportParameter parameter) {
        try {
            JsonNode node = JSON.readTree(parameter.getScriptOnChange() == null ? "{}" : parameter.getScriptOnChange());
            return node != null && node.isObject() && node.path("reportParamRules").asInt() == 1
                    ? node : JSON.createObjectNode();
        } catch (Exception ignored) {
            return JSON.createObjectNode();
        }
    }

    public static boolean viewOnly(List<ReportParameter> parameters) {
        return viewFlag(parameters, "viewOnly");
    }

    /** Cờ {@code reportView.<key>} của báo cáo (khai ở bất kỳ tham số nào); không khai = tắt. */
    public static boolean viewFlag(List<ReportParameter> parameters, String key) {
        return parameters.stream().anyMatch(p -> of(p).path(REPORT_VIEW).path(key).asBoolean());
    }

    /** Cờ {@code reportView.<key>} khai rõ {@code false} — dùng cho cờ mặc định bật (vd {@code delete}). */
    public static boolean viewFlagOff(List<ReportParameter> parameters, String key) {
        return parameters.stream().map(p -> of(p).path(REPORT_VIEW).path(key))
                .anyMatch(flag -> flag.isBoolean() && !flag.asBoolean());
    }

    /** Chuỗi {@code reportView.<key>} của báo cáo (vd câu thông báo riêng); không khai thì {@code null}. */
    public static String viewText(List<ReportParameter> parameters, String key) {
        return parameters.stream().map(p -> of(p).path(REPORT_VIEW).path(key))
                .filter(JsonNode::isTextual).map(JsonNode::asText).findFirst().orElse(null);
    }

    /** Resolve date defaults at request time, rather than persisting a date that becomes stale. */
    public static LocalDate defaultDate(ReportParameter parameter, Map<String, Object> values, LocalDate today) {
        JsonNode rule = of(parameter);
        return switch (rule.path("defaultExpr").asText()) {
            case "NEXT_MONTH" -> today.withDayOfMonth(1).plusMonths(1);
            case "PREVIOUS_YEAR" -> LocalDate.of(today.getYear() - 1, Month.JANUARY, 1);
            case "PREVIOUS_PERIOD" -> switch (String.valueOf(values.get(rule.path("periodParam").asText()))) {
                case "T" -> today.withDayOfMonth(1).minusMonths(1);
                case "Q" -> LocalDate.of(today.getYear(), ((today.getMonthValue() - 1) / 3) * 3 + 1, 1).minusMonths(3);
                default -> null;
            };
            default -> null;
        };
    }

    public static void validate(List<ReportParameter> parameters, Map<String, Object> values, boolean create) {
        for (ReportParameter p : parameters) {
            JsonNode rule = of(p);
            Object value = values.get(p.getHiddenName());
            String text = value == null ? "" : String.valueOf(value).trim();
            requirePresent(p, rule, text, create);
            if (!text.isEmpty()) validateValue(p, rule, value, text);
        }
    }

    private static void requirePresent(ReportParameter p, JsonNode rule, String text, boolean create) {
        boolean required = rule.path(create ? "requiredOnCreate" : "requiredOnExport").asBoolean();
        boolean rejectAll = rule.path(create ? "rejectAllOnCreate" : "rejectAllOnExport").asBoolean();
        if (required && (text.isEmpty() || rejectAll && "ALL".equalsIgnoreCase(text))) {
            throw new ValidationException(rule.path("requiredMessage").asText("Vui lòng nhập " + p.getName() + "."));
        }
    }

    private static void validateValue(ReportParameter p, JsonNode rule, Object value, String text) {
        int max = rule.path("maxLength").asInt();
        if (max > 0 && text.codePointCount(0, text.length()) > max) {
            throw new ValidationException(p.getName() + " không được quá " + max + " ký tự.");
        }
        if (rule.path("maxToday").asBoolean() && dateOf(value).isAfter(LocalDate.now(ZoneId.systemDefault()))) {
            throw new ValidationException(p.getName() + " không được lớn hơn ngày hiện tại.");
        }
        if (rule.path("allowedValues").isArray() && !isAllowed(rule.path("allowedValues"), text)) {
            throw new ValidationException(p.getName() + " không hợp lệ.");
        }
    }

    private static boolean isAllowed(JsonNode allowedValues, String text) {
        for (JsonNode allowed : allowedValues) {
            if (allowed.asText().equalsIgnoreCase(text)) return true;
        }
        return false;
    }

    public static void applyPeriod(ReportInstance instance, List<ReportParameter> parameters, Map<String, Object> values) {
        for (ReportParameter p : parameters) {
            if (of(p).path("periodYear").asBoolean() && values.get(p.getHiddenName()) != null) {
                LocalDate date = dateOf(values.get(p.getHiddenName()));
                instance.setPeriodType("N");
                instance.setTime(LocalDate.of(date.getYear(), Month.JANUARY, 1));
            }
        }
    }

    public static LocalDate dateOf(Object value) {
        if (value instanceof LocalDate date) return date;
        if (value instanceof java.sql.Date date) return date.toLocalDate();
        if (value instanceof Date date) return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        String text = String.valueOf(value).trim();
        try {
            if (text.matches("\\d{4}")) return LocalDate.of(Integer.parseInt(text), Month.JANUARY, 1);
            if (text.matches("\\d{4}-\\d{2}-\\d{2}.*")) return LocalDate.parse(text.substring(0, 10));
            return LocalDate.parse(text, DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT));
        } catch (RuntimeException ex) {
            throw new ValidationException("Ngày ban hành không hợp lệ (định dạng dd/MM/yyyy).", ex);
        }
    }
}
