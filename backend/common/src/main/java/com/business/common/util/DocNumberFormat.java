package com.business.common.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dựng số chứng từ từ nguyên tắc sinh số {@code DOC_TYPE.NUMBERING_RULE} — hàm thuần, không đụng DB.
 *
 * <p>Nguyên tắc có 2 dạng đang tồn tại trên DEV (06/10):</p>
 * <ul>
 *   <li>Chuỗi mẫu {@code {MaChungTu}/{So}/{Nam}/{ChiCuc}/{Phong}} (hoặc nối bằng {@code -}, khoảng trắng);</li>
 *   <li>Mảng JSON tên thành phần {@code ["So","MaChungTu","Nam"]} do màn Danh mục chứng từ lưu — ghép bằng {@code /}.</li>
 * </ul>
 *
 * <p>Thành phần nào không có giá trị (vd {@code {DiemKho}} khi nơi gọi không truyền, hay {@code {Ma}} gõ sai)
 * thì BỎ cùng dấu phân cách đứng trước — không để lại {@code "STD-0001-2026--"}.</p>
 */
public final class DocNumberFormat {

    /** Dùng khi danh mục chưa khai nguyên tắc — vẫn phải ra một số duy nhất để lưu được. */
    public static final String FALLBACK_RULE = "{MaChungTu}/{So}/{Nam}/{ChiCuc}";

    private static final Pattern JSON_ITEM = Pattern.compile("\"([A-Za-z_]+)\"");
    private static final Pattern TOKEN = Pattern.compile("\\{([A-Za-z_]+)}");
    private static final Pattern LEFTOVER = Pattern.compile("[-/ ]?\\{[A-Za-z_]+}");
    /** Dấu phân cách còn sót ở đầu chuỗi khi thành phần ĐẦU TIÊN bị bỏ (vd {@code {Ma}/{So}} → {@code /0001}). */
    private static final Pattern LEADING_SEPARATORS = Pattern.compile("^[-/ ]+");
    /** Dấu phân cách còn sót ở cuối chuỗi khi thành phần CUỐI bị bỏ. */
    private static final Pattern TRAILING_SEPARATORS = Pattern.compile("[-/ ]+$");

    private DocNumberFormat() {
    }

    /** Chuẩn hóa nguyên tắc về dạng chuỗi mẫu {@code {A}/{B}}; rỗng → {@link #FALLBACK_RULE}. */
    public static String normalizeRule(String rule) {
        if (rule == null || rule.isBlank()) {
            return FALLBACK_RULE;
        }
        String trimmed = rule.trim();
        if (!trimmed.startsWith("[")) {
            return trimmed;
        }
        List<String> parts = new ArrayList<>();
        Matcher matcher = JSON_ITEM.matcher(trimmed);
        while (matcher.find()) {
            parts.add("{" + matcher.group(1) + "}");
        }
        return parts.isEmpty() ? FALLBACK_RULE : String.join("/", parts);
    }

    /**
     * Thay từng thành phần bằng giá trị. Khóa map so khớp KHÔNG phân biệt hoa thường và bỏ dấu gạch dưới,
     * nên {@code {ChiCuc}}, {@code {CHI_CUC}} đều ăn giá trị của khóa {@code ChiCuc} (AP_DOMAIN NUMBERING_RULE
     * đang có cả 2 kiểu mã).
     */
    public static String format(String rule, Map<String, String> values) {
        String template = normalizeRule(rule);
        Matcher matcher = TOKEN.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = lookup(values, matcher.group(1));
            matcher.appendReplacement(out, Matcher.quoteReplacement(
                    value == null ? matcher.group(0) : value));
        }
        matcher.appendTail(out);
        String cleaned = LEFTOVER.matcher(out.toString()).replaceAll("");
        cleaned = LEADING_SEPARATORS.matcher(cleaned).replaceFirst("");
        return TRAILING_SEPARATORS.matcher(cleaned).replaceFirst("");
    }

    /** Nguyên tắc (đã chuẩn hóa) có chứa thành phần {@code token} không — so khớp như {@link #format}. */
    public static boolean usesToken(String rule, String token) {
        Matcher matcher = TOKEN.matcher(normalizeRule(rule));
        while (matcher.find()) {
            if (key(matcher.group(1)).equals(key(token))) {
                return true;
            }
        }
        return false;
    }

    private static String lookup(Map<String, String> values, String token) {
        String wanted = key(token);
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (key(entry.getKey()).equals(wanted)) {
                String value = entry.getValue();
                return value == null || value.isBlank() ? null : value.trim();
            }
        }
        return null;
    }

    private static String key(String token) {
        return token == null ? "" : token.replace("_", "").toUpperCase();
    }
}
