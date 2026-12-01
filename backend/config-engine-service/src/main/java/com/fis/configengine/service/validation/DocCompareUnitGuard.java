package com.fis.configengine.service.validation;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Điều kiện ĐVT của luật {@code COMPARE} ô đầu form — {@code RULE_PARAM = SAME_UNIT(LƯỚI.CỘT_ĐVT, 'đvt' | FIELD_KEY)}: chỉ so
 * khi MỌI dòng có dữ liệu của lưới cùng ĐVT với ĐVT đích (không phân biệt hoa thường). Danh mục ĐVT (AP_DOMAIN UOM / UNIT)
 * chưa có hệ số quy đổi ⇒ khác ĐVT, dòng thiếu ĐVT hoặc lưới không có trong lần gửi thì KHÔNG so — tránh cảnh báo giả kiểu
 * "tổng SL theo tấn/bao lệch khối lượng kg của Bảng kê" (PXK P-10). Cùng cú pháp với FE ({@code doc-compare-unit.util.ts}).
 *
 * <p>RULE_PARAM rỗng / không đúng dạng ⇒ luật so như cũ (27 luật COMPARE hiện có không khai RULE_PARAM).</p>
 */
public final class DocCompareUnitGuard {

    private static final Pattern SAME_UNIT = Pattern.compile(
            "^SAME_UNIT\\s*\\(\\s*([A-Z_]\\w*)\\s*\\.\\s*([A-Z_]\\w*)\\s*,\\s*(?:'([^']*)'|([A-Z_]\\w*))\\s*\\)$",
            Pattern.CASE_INSENSITIVE);

    private DocCompareUnitGuard() {
    }

    /** Luật COMPARE được so lúc này không (theo điều kiện ĐVT trong {@code ruleParam}). */
    public static boolean allows(String ruleParam, Map<String, String> attrs, Map<String, List<Map<String, String>>> grids) {
        Matcher m = ruleParam == null ? null : SAME_UNIT.matcher(ruleParam.trim());
        if (m == null || !m.matches()) {
            return true;
        }
        String target = m.group(3) != null ? m.group(3) : valueOf(attrs, m.group(4));
        if (target == null || target.isBlank()) {
            return false;
        }
        Optional<List<Map<String, String>>> rows = rowsOf(grids, m.group(1));
        if (rows.isEmpty()) {
            return false;
        }
        List<Map<String, String>> filled = rows.get().stream().filter(DocCompareUnitGuard::hasData).toList();
        String unit = norm(target);
        return !filled.isEmpty() && filled.stream().allMatch(row -> unit.equals(norm(valueOf(row, m.group(2)))));
    }

    private static Optional<List<Map<String, String>>> rowsOf(Map<String, List<Map<String, String>>> grids, String gridKey) {
        if (grids == null) {
            return Optional.empty();
        }
        return grids.entrySet().stream()
                .filter(en -> en.getKey() != null && en.getKey().equalsIgnoreCase(gridKey))
                .map(en -> en.getValue() == null ? List.<Map<String, String>>of() : en.getValue())
                .findFirst();
    }

    private static boolean hasData(Map<String, String> row) {
        return row != null && row.values().stream().filter(Objects::nonNull).anyMatch(v -> !v.isBlank());
    }

    private static String valueOf(Map<String, String> values, String key) {
        if (values == null) {
            return null;
        }
        return values.entrySet().stream()
                .filter(en -> en.getKey() != null && en.getKey().equalsIgnoreCase(key))
                .map(Map.Entry::getValue).filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static String norm(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
