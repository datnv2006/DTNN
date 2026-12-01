package com.fis.configengine.service.validation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DEFAULT_EXPR đếm dòng gộp nhiều lưới và ghép chuỗi hiển thị — để thanh tổng hợp kiểu "Tổng số chỉ tiêu: n · Đạt: n · Không đạt: n"
 * khai được bằng cấu hình thay vì viết riêng cho từng chứng từ. Cùng cú pháp với FE ({@code grid-count-expr.util.ts} + TEXT):
 * <ul>
 *   <li>{@code COUNT_IF(G1|G2.FIELD, v1[, v2…])} — số dòng có FIELD bằng một trong các giá trị (chữ trần {@code 0} hoặc {@code 'chuỗi'})</li>
 *   <li>{@code COUNT_FILLED(G1|G2.F1|F2…)} — số dòng có ít nhất một cột trong danh sách đã nhập</li>
 *   <li>{@code TEXT('… {BIỂU THỨC} …')} — mỗi {@code {…}} là một DEFAULT_EXPR (FIELD_KEY, ROW_COUNT/SUM…, COUNT_IF/COUNT_FILLED)</li>
 * </ul>
 * FE chỉ đếm lưới đang hiện và gửi lưới đang ẩn là {@code []} khi lưu ⇒ đếm theo dữ liệu gửi lên là khớp FE.
 */
public final class DocGridCountExpr {

    private static final String NAME = "[A-Z_]\\w*";
    private static final String NAMES = NAME + "(?:\\s*+\\|\\s*+" + NAME + ")*+";
    // Chuỗi trong nháy viết POSSESSIVE (++ / *+): dạng thường đệ quy theo từng ký tự ⇒ StackOverflowError với chuỗi ~300 ký tự
    // trên luồng -Xss256k của container DEV (PKNCL CRITERIA_SUMMARY, 31/10) — như STRING_LITERAL của DocFieldOptionService.
    // Danh sách giá trị (nhóm 3) chỉ bắt thô ", …"; hợp lệ hay không do validValueList() duyệt bằng vòng lặp — không dùng
    // regex lặp nhóm có nhánh | (có thể tràn stack với chuỗi dài).
    private static final Pattern COUNT_IF = Pattern.compile(
            "^COUNT_IF\\s*\\(\\s*(" + NAMES + ")\\s*\\.\\s*(" + NAME + ")\\s*(,[\\s\\S]*)\\)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern COUNT_FILLED = Pattern.compile(
            "^COUNT_FILLED\\s*\\(\\s*(" + NAMES + ")\\s*\\.\\s*(" + NAMES + ")\\s*\\)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern VALUE_TOKEN = Pattern.compile("'((?:[^']++|'')*+)'|([\\w.-]+)");
    private static final Pattern TEXT = Pattern.compile("^TEXT\\s*\\(\\s*'((?:[^']++|'')*+)'\\s*\\)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}]+)\\}");

    private DocGridCountExpr() {
    }

    /** Biểu thức thuộc nhóm này (COUNT_IF / COUNT_FILLED / TEXT). */
    public static boolean handles(String expr) {
        String e = expr == null ? "" : expr.trim();
        return matchCountIf(e) != null || COUNT_FILLED.matcher(e).matches() || TEXT.matcher(e).matches();
    }

    /** Matcher đã khớp của {@code COUNT_IF(...)} (kể cả danh sách giá trị hợp lệ); null nếu {@code expr} không phải. */
    private static Matcher matchCountIf(String expr) {
        Matcher m = COUNT_IF.matcher(expr);
        return m.matches() && validValueList(m.group(3)) ? m : null;
    }

    /** {@code (,\s*GIÁ_TRỊ\s*)+} với GIÁ_TRỊ = {@code 'chuỗi'} (nháy đôi '' là nháy) hoặc chữ trần {@code [\w.-]+}. */
    private static boolean validValueList(String list) {
        Matcher token = VALUE_TOKEN.matcher(list);
        int pos = 0;
        int count = 0;
        while (pos < list.length()) {
            if (list.charAt(pos) != ',') {
                return false;
            }
            pos = skipSpaces(list, pos + 1);
            token.region(pos, list.length());
            if (!token.lookingAt()) {
                return false;
            }
            pos = skipSpaces(list, token.end());
            count++;
        }
        return count > 0;
    }

    /** Bỏ qua khoảng trắng như {@code \s} của regex: space, \t, \n, \x0B, \f, \r. */
    private static int skipSpaces(String s, int from) {
        int i = from;
        while (i < s.length() && " \t\n\u000B\f\r".indexOf(s.charAt(i)) >= 0) {
            i++;
        }
        return i;
    }

    /**
     * Giá trị tính lại; rỗng khi không thuộc nhóm này hoặc có lưới được nhắc tới mà không có trong lần gửi (sửa một phần) — caller
     * giữ giá trị cũ.
     */
    public static Optional<String> eval(String expr, Map<String, String> attrs, Map<String, List<Map<String, String>>> grids) {
        String e = expr == null ? "" : expr.trim();
        Matcher text = TEXT.matcher(e);
        if (text.matches()) {
            return text(text.group(1).replace("''", "'"), attrs, grids);
        }
        return count(e, grids).map(String::valueOf);
    }

    private static Optional<String> text(String template, Map<String, String> attrs,
                                         Map<String, List<Map<String, String>>> grids) {
        Matcher m = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String inner = m.group(1).trim();
            String part;
            if (matchCountIf(inner) != null || COUNT_FILLED.matcher(inner).matches()) {
                Optional<Long> n = count(inner, grids);
                if (n.isEmpty()) {
                    return Optional.empty();
                }
                part = String.valueOf(n.get());
            } else {
                part = DocFieldExpressionEvaluator.evalDefault(inner, attrs, grids).orElse("");
            }
            m.appendReplacement(out, Matcher.quoteReplacement(part));
        }
        m.appendTail(out);
        return Optional.of(out.toString());
    }

    private static Optional<Long> count(String expr, Map<String, List<Map<String, String>>> grids) {
        Matcher countIf = matchCountIf(expr);
        if (countIf != null) {
            Set<String> values = new HashSet<>();
            Matcher v = VALUE_TOKEN.matcher(countIf.group(3));
            while (v.find()) {
                values.add(v.group(1) != null ? v.group(1).replace("''", "'") : v.group(2));
            }
            String col = countIf.group(2);
            return rowsOf(grids, countIf.group(1)).map(rows -> rows.stream().filter(r -> values.contains(cell(r, col))).count());
        }
        Matcher filled = COUNT_FILLED.matcher(expr);
        if (filled.matches()) {
            List<String> cols = split(filled.group(2));
            return rowsOf(grids, filled.group(1))
                    .map(rows -> rows.stream().filter(r -> cols.stream().anyMatch(c -> !cell(r, c).isEmpty())).count());
        }
        return Optional.empty();
    }

    private static List<String> split(String names) {
        return List.of(names.split("\\|")).stream().map(String::trim).toList();
    }

    /** Dòng của mọi lưới được nhắc tới; rỗng (Optional) khi có lưới không có trong lần gửi. */
    private static Optional<List<Map<String, String>>> rowsOf(Map<String, List<Map<String, String>>> grids, String gridKeys) {
        List<Map<String, String>> rows = new ArrayList<>();
        for (String wanted : split(gridKeys)) {
            Optional<List<Map<String, String>>> found = gridRows(grids, wanted);
            if (found.isEmpty()) {
                return Optional.empty();
            }
            rows.addAll(found.get());
        }
        return Optional.of(rows);
    }

    private static Optional<List<Map<String, String>>> gridRows(Map<String, List<Map<String, String>>> grids,
                                                                String wanted) {
        if (grids == null) {
            return Optional.empty();
        }
        return grids.entrySet().stream()
                .filter(en -> en.getKey() != null && en.getKey().equalsIgnoreCase(wanted))
                .map(en -> en.getValue() == null ? List.<Map<String, String>>of() : en.getValue())
                .findFirst();
    }

    private static String cell(Map<String, String> row, String key) {
        if (row == null) {
            return "";
        }
        for (Map.Entry<String, String> en : row.entrySet()) {
            if (en.getKey() != null && en.getKey().equalsIgnoreCase(key)) {
                return en.getValue() == null ? "" : en.getValue().trim();
            }
        }
        return "";
    }
}
