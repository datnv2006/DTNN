package com.fis.feed.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Kiểu tên khoá của bản tin (spec chốt §9) + hàm đổi tên 2 chiều dùng chung cho builder và validator.
 * Chữ số giữ nguyên: {@code pl28_chi_tiet} ↔ {@code pl28ChiTiet}. Khứ hồi chính xác với tên snake/camel hợp lệ KHÔNG có
 * chữ số đứng đầu một đoạn ({@code chi_tiet_2} → {@code chiTiet2} → {@code chi_tiet2}: ổn định từ vòng thứ hai; hai tên
 * {@code chi_tiet_2}/{@code chi_tiet2} ra cùng một khoá CAMEL nên validator coi là trùng).
 */
public final class FeedKeyStyle {

    public static final String SNAKE = "SNAKE";
    public static final String CAMEL = "CAMEL";
    /** camelCase tiếng Anh (§10): khoá cố định đổi sang bộ tiếng Anh, tên trường/mảng chuẩn hoá camel như CAMEL. */
    public static final String EN_CAMEL = "EN_CAMEL";
    public static final List<String> STYLES = List.of(SNAKE, CAMEL, EN_CAMEL);
    /** Kiểu mặc định khi bỏ trống (entity/DTO/API). Cấu hình cũ trong DB vẫn mang giá trị đã lưu. */
    public static final String DEFAULT = EN_CAMEL;

    /** Khoá cố định của bản tin: tên chuẩn (snake, tiếng Việt) → tên tiếng Anh khi EN_CAMEL. */
    private static final Map<String, String> EN_FIXED = new LinkedHashMap<>();

    static {
        EN_FIXED.put("bang", "table");
        EN_FIXED.put("ma_nguon", "sourceCode");
        EN_FIXED.put("khoa_nguon", "sourceKey");
        EN_FIXED.put("phien_ban", "schemaVersion");
        EN_FIXED.put("ngay_cap_nhat_nguon", "sourceUpdatedAt");
        EN_FIXED.put("da_xoa", "deleted");
        EN_FIXED.put("trang_thai_nguon", "sourceStatus");
        EN_FIXED.put("du_lieu", "data");
        EN_FIXED.put("so_dong", "rowNo");
    }

    private FeedKeyStyle() {
    }

    /** Chuẩn hoá giá trị cột/DTO: rỗng ⇒ {@link #DEFAULT}; không thuộc {@link #STYLES} ⇒ {@code null}. */
    public static String parse(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT;
        }
        String v = value.trim().toUpperCase(Locale.ROOT);
        return STYLES.contains(v) ? v : null;
    }

    /** {@code soPhieu} → {@code so_phieu}; đã là snake thì giữ nguyên. */
    public static String toSnake(String name) {
        if (name == null || name.isEmpty()) {
            return name;
        }
        StringBuilder sb = new StringBuilder(name.length() + 4);
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isUpperCase(c)) {
                if (!sb.isEmpty() && sb.charAt(sb.length() - 1) != '_') {
                    sb.append('_');
                }
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** {@code so_phieu} → {@code soPhieu}; đã là camel thì giữ nguyên. */
    public static String toCamel(String name) {
        if (name == null || name.isEmpty()) {
            return name;
        }
        StringBuilder sb = new StringBuilder(name.length());
        boolean upperNext = false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '_') {
                upperNext = !sb.isEmpty();
            } else {
                sb.append(upperNext ? Character.toUpperCase(c) : c);
                upperNext = false;
            }
        }
        return sb.toString();
    }

    /** Đưa tên TRƯỜNG/MẢNG về kiểu {@code style}; kiểu lạ/null ⇒ SNAKE (đường ráp không bao giờ ném). */
    public static String apply(String name, String style) {
        return CAMEL.equals(style) || EN_CAMEL.equals(style) ? toCamel(name) : toSnake(name);
    }

    /** Khoá CỐ ĐỊNH của bản tin ({@code FeedRecordBuilder.F_*}, tên snake chuẩn) theo kiểu. */
    public static String fixedKey(String snakeName, String style) {
        return EN_CAMEL.equals(style) ? EN_FIXED.getOrDefault(snakeName, toCamel(snakeName)) : apply(snakeName, style);
    }

    /** Bộ khoá cố định (tên bị chặn) của kiểu, theo thứ tự cố định: SNAKE = snake; CAMEL = camel của snake; EN_CAMEL = tiếng Anh. */
    public static List<String> reservedNames(String style) {
        return EN_FIXED.keySet().stream().map(k -> fixedKey(k, style)).sorted().toList();
    }

    /** Tên trường/mảng có trùng khoá cố định của kiểu không — so SAU chuẩn hoá (chặn {@code phienBan}, {@code sourceKey}...). */
    public static boolean isReserved(String name, String style) {
        if (EN_CAMEL.equals(style)) {
            return Set.copyOf(EN_FIXED.values()).contains(toCamel(name));
        }
        return EN_FIXED.containsKey(toSnake(name));
    }
}
