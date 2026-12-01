package com.fis.configengine.service.validation;

import com.business.common.constants.DocContextKeys;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocHeaderDto;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.time.Year;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tính {@code VISIBLE_WHEN} / {@code READONLY_WHEN} / {@code DEFAULT_EXPR} của {@code DOC_TYPE_FIELD} ở backend —
 * bản đối xứng của {@code document-field-dependency.util.ts} bên FE, cùng ngữ pháp để hai bên ra cùng kết quả.
 *
 * <p>Điều kiện: {@code expr := term (OR term)*}, {@code term := factor (AND factor)*},
 * {@code factor := NOT factor | (expr) | cmp | TRUE | FALSE},
 * {@code cmp := KEY (= | != | <>) literal | KEY [NOT] IN (literal, ...)}. So sánh theo chuỗi; khoá không có
 * trong ngữ cảnh coi như rỗng. Tên khoá không phân biệt hoa thường.</p>
 *
 * <p>Biểu thức hỏng: {@code VISIBLE_WHEN} ⇒ HIỆN, {@code READONLY_WHEN} ⇒ KHÔNG khoá, {@code DEFAULT_EXPR} ⇒ không
 * điền — cùng chính sách FE: ẩn/khoá nhầm một ô là người dùng không lưu được mà không biết vì sao.</p>
 */
@Slf4j
public final class DocFieldExpressionEvaluator {

    /** Hằng chuỗi trong dấu nháy đơn, {@code ''} là một dấu nháy; nhóm 1 là phần ruột. Thử trước hai mẫu còn lại. */
    private static final Pattern STRING_TOKEN = Pattern.compile("\\s*'([^']*(?:''[^']*)*)'");
    /** Số (nhóm 1) hoặc toán tử so sánh (nhóm 2). Tách khỏi {@link #WORD_TOKEN} để mỗi regex đủ ngắn, dễ đọc. */
    private static final Pattern NUMBER_OP_TOKEN = Pattern.compile("\\s*(?:(-?\\d+(?:\\.\\d+)?)|(!=|<>|=))");
    /** Dấu ngoặc / phẩy (nhóm 1) hoặc định danh (nhóm 2). */
    private static final Pattern WORD_TOKEN = Pattern.compile("\\s*(?:([(),])|([A-Za-z_][\\w.]*))");
    private static final Pattern AGGREGATE = Pattern.compile(
            "^(ROW_COUNT|SUM|COUNT_DISTINCT)\\s*\\(\\s*([A-Z_]\\w*)(?:\\.([A-Z_]\\w*))?\\s*\\)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER = Pattern.compile("^-?\\d+(?:\\.\\d+)?$");
    private static final Pattern FIELD = Pattern.compile("^[A-Za-z_]\\w*$");
    private static final Pattern STRING = Pattern.compile("^'[^']*(?:''[^']*)*'$");

    /** Bí danh tương thích dữ liệu cũ của {@code READONLY_WHEN}: luôn khoá. */
    public static final String ALWAYS = "ALWAYS";
    /** {@code DEFAULT_EXPR}: năm hiện tại (vd Năm kế hoạch mặc định năm nay). */
    public static final String CURRENT_YEAR = "CURRENT_YEAR";

    /**
     * Biến ngữ cảnh chỉ có khi tính {@code APPLY_WHEN} của luật kiểm tra ({@code DocFieldValidationService}): bước đang
     * kiểm — {@link #STEP_SAVE} khi Lưu, {@link #STEP_SUBMIT} khi Gửi duyệt. Luật khai {@code STEP = 'SUBMIT'} không chặn
     * Lưu nháp. Không có ở {@code VISIBLE_WHEN}/{@code READONLY_WHEN} (FE không có biến này).
     */
    public static final String STEP = "STEP";
    public static final String STEP_SAVE = "SAVE";
    public static final String STEP_SUBMIT = "SUBMIT";

    /** Biến ngữ cảnh: mã nhóm hàng của menu / danh sách mã loại hàng của nhóm (phẩy). */
    public static final String CATEGORY_CODE = DocContextKeys.CATEGORY_CODE;
    public static final String CATEGORY_CODES = DocContextKeys.CATEGORY_CODES;

    /**
     * {@code KEY [NOT] LIKE 'mẫu'} (thống nhất với FE): CHỈ {@code %} là ký tự đại diện (0..n ký tự, kể cả xuống dòng); {@code _}
     * và mọi ký tự khác (kể cả ký tự regex) khớp nguyên văn; không có ký tự escape cho {@code %}; khớp TOÀN chuỗi, phân biệt
     * hoa/thường như {@code =}. Không phải LIKE của SQL (ở đó {@code _} là đại diện).
     */
    static boolean likeMatches(String actual, String pattern) {
        StringBuilder regex = new StringBuilder();
        int from = 0;
        for (int at = pattern.indexOf('%'); at >= 0; at = pattern.indexOf('%', from)) {
            appendLiteral(regex, pattern.substring(from, at));
            regex.append(".*");
            from = at + 1;
        }
        appendLiteral(regex, pattern.substring(from));
        return Pattern.compile(regex.toString(), Pattern.DOTALL).matcher(actual).matches();
    }

    private static void appendLiteral(StringBuilder regex, String literal) {
        if (!literal.isEmpty()) {
            regex.append(Pattern.quote(literal));
        }
    }

    private enum Kind { ID, STR, OP, LP, RP, COMMA }

    private record Token(Kind kind, String value) { }

    private DocFieldExpressionEvaluator() {
    }

    // ==== ngữ cảnh ====

    /**
     * Mã NHÓM hàng của chứng từ: client gửi kèm ({@code DocHeaderDto.categoryCode}, lúc mở từ menu) hoặc, khi không có
     * (chứng từ cũ mở qua link thông báo / Việc của tôi không mang mã menu), nhóm đã lưu lúc tạo ở attr
     * {@link AppConstants#GOODS_CATEGORY_ATTR_KEY}. Mã loại hàng cũ ({@code VT-CHCN}) quy về nhóm qua AP_DOMAIN.
     */
    public static String categoryGroupOf(String categoryCode, Map<String, String> attrs) {
        String group = trimToNull(categoryCode);
        if (group == null && attrs != null) {
            group = trimToNull(caseInsensitive(attrs).get(AppConstants.GOODS_CATEGORY_ATTR_KEY));
        }
        return CategoryCodesResolver.groupOf(group);
    }

    /**
     * Ngữ cảnh tính biểu thức: giá trị mọi ô đầu form cộng ngữ cảnh chuẩn (CATEGORY_CODE, CATEGORY_CODES, METHOD,
     * MENU_CODE, FORM_MODE, ENTRY_SOURCE, DIRECTION, PROCESS_KEY của chứng từ đã lưu) — cùng bộ khoá FE ({@code currentValues}). Ô của form thắng ngữ
     * cảnh chuẩn khi đã có giá trị — TRỪ {@code CATEGORY_CODE} (chứng từ có nhóm thì nhóm thắng) và
     * {@code CATEGORY_CODES} (luôn do BE tra AP_DOMAIN): attrs client gửi không đè được, vì chúng quyết định ẩn ô ⇒
     * bỏ luật bắt buộc ở BE.
     *
     * <p>{@code CATEGORY_CODE} = mã NHÓM hàng của menu; {@code CATEGORY_CODES} = danh sách mã loại hàng của nhóm đó do
     * BE tự tra ở AP_DOMAIN ({@link CategoryCodesResolver}), không nhận từ client. Không còn suy {@code GOODS_CLASS} theo
     * tiền tố mã: khoá này chỉ có khi ô của form mang nó.</p>
     */
    public static Map<String, String> buildContext(DocHeaderDto dto, Map<String, String> attrs,
                                                   String direction, boolean edit) {
        Map<String, String> ctx = caseInsensitive(attrs);
        String group = categoryGroupOf(dto.getCategoryCode(), ctx);
        if (group != null) {
            ctx.put(CATEGORY_CODE, group);
            ctx.put(CATEGORY_CODES, CategoryCodesResolver.codesTextOf(dto.getMenuCode(), group));
        } else if (!isBlank(ctx.get(CATEGORY_CODE))) {
            // chứng từ không mang nhóm (mở ngoài menu): danh sách mã vẫn do BE tra, không lấy của client
            ctx.put(CATEGORY_CODES, CategoryCodesResolver.codesTextOf(null, ctx.get(CATEGORY_CODE)));
        } else {
            ctx.remove(CATEGORY_CODES);
        }
        putIfBlank(ctx, "METHOD", dto.getMethod());
        putIfBlank(ctx, "MENU_CODE", dto.getMenuCode());
        putIfBlank(ctx, "FORM_MODE", edit ? "EDIT" : "CREATE");
        String entrySource;
        if (!isBlank(dto.getEntrySource())) {
            entrySource = dto.getEntrySource().trim().toUpperCase(Locale.ROOT);
        } else {
            entrySource = isBlank(dto.getMenuCode()) ? "DIRECT" : "WORKFLOW";
        }
        putIfBlank(ctx, "ENTRY_SOURCE", entrySource);
        putIfBlank(ctx, "DIRECTION", direction == null ? null : direction.trim().toUpperCase(Locale.ROOT));
        // PROCESS_KEY là khoá HỆ THỐNG: luôn xoá bản client đưa qua attrs rồi mới đặt giá trị của chứng từ đã lưu (DTO chỉ đọc)
        ctx.remove("PROCESS_KEY");
        if (!isBlank(dto.getProcessKey())) {
            ctx.put("PROCESS_KEY", dto.getProcessKey().trim());
        }
        return ctx;
    }

    private static String trimToNull(String s) {
        return isBlank(s) ? null : s.trim();
    }

    // ==== VISIBLE_WHEN / READONLY_WHEN ====

    /** Rỗng ⇒ hiện; biểu thức hỏng ⇒ hiện (kèm cảnh báo). */
    public static boolean isVisible(String expr, Map<String, String> ctx) {
        if (isBlank(expr)) {
            return true;
        }
        try {
            return new Parser(tokenize(expr), caseInsensitive(ctx)).parse();
        } catch (IllegalArgumentException e) {
            log.warn("[VISIBLE_WHEN] bỏ qua biểu thức không hợp lệ: {} ({})", expr, e.getMessage());
            return true;
        }
    }

    /** Rỗng ⇒ không khoá; {@code ALWAYS} ⇒ khoá; biểu thức hỏng ⇒ không khoá (kèm cảnh báo). */
    public static boolean isReadonly(String expr, Map<String, String> ctx) {
        if (isBlank(expr)) {
            return false;
        }
        if (isAlways(expr)) {
            return true;
        }
        try {
            return new Parser(tokenize(expr), caseInsensitive(ctx)).parse();
        } catch (IllegalArgumentException e) {
            log.warn("[READONLY_WHEN] bỏ qua biểu thức không hợp lệ: {} ({})", expr, e.getMessage());
            return false;
        }
    }

    public static boolean isAlways(String expr) {
        return expr != null && ALWAYS.equalsIgnoreCase(expr.trim());
    }

    // ==== APPLY_WHEN của luật kiểm tra ====

    /** Rỗng ⇒ áp luật; biểu thức hỏng ⇒ áp luật (kèm cảnh báo) — cùng chính sách APPLY_WHEN cũ: an toàn hơn bỏ qua. */
    public static boolean appliesWhen(String expr, Map<String, String> ctx) {
        if (isBlank(expr)) {
            return true;
        }
        try {
            return new Parser(tokenize(expr), caseInsensitive(ctx)).parse();
        } catch (IllegalArgumentException e) {
            log.warn("[APPLY_WHEN] biểu thức không hợp lệ, luôn áp luật: {} ({})", expr, e.getMessage());
            return true;
        }
    }

    /**
     * Điều kiện chặt (nhãn theo điều kiện — luật {@code LABEL}): rỗng ⇒ khớp; biểu thức hỏng ⇒ KHÔNG khớp (giữ nhãn gốc,
     * kèm cảnh báo) — khác {@link #appliesWhen}, nơi áp luật là hướng an toàn.
     */
    public static boolean matchesStrict(String expr, Map<String, String> ctx) {
        if (isBlank(expr)) {
            return true;
        }
        try {
            return new Parser(tokenize(expr), caseInsensitive(ctx)).parse();
        } catch (IllegalArgumentException e) {
            log.warn("Biểu thức điều kiện không hợp lệ, coi như KHÔNG khớp (LABEL / ACTION_POLICY): {} ({})", expr, e.getMessage());
            return false;
        }
    }

    /** {@code expr} có nhắc tên khoá {@code key} (không phân biệt hoa thường; chữ trong dấu nháy không tính); không đọc được ⇒ false. */
    public static boolean mentions(String expr, String key) {
        if (isBlank(expr)) {
            return false;
        }
        try {
            return tokenize(expr).stream().anyMatch(t -> t.kind() == Kind.ID && t.value().equalsIgnoreCase(key));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // ==== DEFAULT_EXPR ====

    /**
     * {@code SOURCE_FIRST()}: ô chọn của lưới được giao diện chọn sẵn lựa chọn ĐẦU TIÊN của nguồn (vd Giá nhập theo Thẻ kiểm kê
     * sắp tăng dần). Người dùng chọn lại được nên BE lưu giá trị gửi lên, không tự điền.
     */
    public static boolean isSourceFirst(String expr) {
        return expr != null && expr.trim().matches("(?i)SOURCE_FIRST\\s*\\(\\s*\\)");
    }

    /** Mặc định lấy từ nguồn SQL/API đã cấu hình của chính trường, chỉ áp dụng khi tạo mới. */
    public static boolean isSourceDefault(String expr) {
        return expr != null && expr.trim().matches("(?i)SOURCE_VALUE\\s*\\(\\s*\\)");
    }

    /**
     * Giá trị mặc định theo từ vựng cấu hình chứng từ: {@code ROW_COUNT(GRID)}, {@code SUM(GRID.FIELD)},
     * {@code COUNT_DISTINCT(GRID.FIELD)}, {@code CURRENT_YEAR}, hằng chuỗi/số/TRUE/FALSE, hoặc tên FIELD_KEY để sao
     * chép ô khác. {@code SOURCE_VALUE()} được nhận diện nhưng caller có I/O phải truy vấn nguồn của trường.
     *
     * @return rỗng khi biểu thức hỏng, là {@code NULL}, hoặc ô nguồn chưa có giá trị — caller không được ghi gì
     */
    public static Optional<String> evalDefault(String expr, Map<String, String> ctx,
                                               Map<String, List<Map<String, String>>> grids) {
        String e = expr == null ? "" : expr.trim();
        if (e.isEmpty()) {
            return Optional.empty();
        }
        if (isComputedElsewhere(e)) {
            return Optional.empty();
        }
        Matcher aggregate = AGGREGATE.matcher(e);
        if (aggregate.matches()) {
            return evalAggregate(aggregate.group(1).toUpperCase(Locale.ROOT), aggregate.group(2), aggregate.group(3),
                    grids == null ? Map.of() : grids);
        }
        if (STRING.matcher(e).matches()) {
            return Optional.of(e.substring(1, e.length() - 1).replace("''", "'"));
        }
        if (NUMBER.matcher(e).matches()) {
            return Optional.of(plain(new BigDecimal(e)));
        }
        if ("TRUE".equalsIgnoreCase(e) || "FALSE".equalsIgnoreCase(e)) {
            return Optional.of(e.toLowerCase(Locale.ROOT));
        }
        if ("NULL".equalsIgnoreCase(e)) {
            return Optional.empty();
        }
        // Trước nhánh FIELD: CURRENT_YEAR cũng khớp dạng tên FIELD_KEY
        if (CURRENT_YEAR.equalsIgnoreCase(e)) {
            return Optional.of(String.valueOf(Year.now(ZoneId.systemDefault()).getValue()));
        }
        if (FIELD.matcher(e).matches()) {
            String value = caseInsensitive(ctx).get(e);
            return isBlank(value) ? Optional.empty() : Optional.of(value);
        }
        log.warn("[DEFAULT_EXPR] bỏ qua biểu thức không hợp lệ: {}", expr);
        return Optional.empty();
    }

    /**
     * Biểu thức do nơi khác tính: SOURCE_VALUE() cần truy vấn nguồn (DocFieldPolicyService; evaluator thuần không gọi I/O);
     * SOURCE_FIRST() do giao diện chọn sẵn;
     * FIRST_ROW(GRID.FIELD[, GRID.FIELD]) và JOIN_DISTINCT(GRID.FIELD) do DocAggregateDefaults tính khi lưu (cần tra tên
     * người dùng); WORDS(FIELD[, 'đơn vị']) đọc số thành chữ do FE tính, BE lưu giá trị FE gửi; COUNT_IF / COUNT_FILLED / TEXT do
     * {@link DocGridCountExpr} tính khi lưu.
     */
    private static boolean isComputedElsewhere(String e) {
        if (e == null) {
            return false;
        }
        return isSourceDefault(e)
                || isSourceFirst(e)
                || e.regionMatches(true, 0, "FIRST_ROW", 0, 9)
                || e.regionMatches(true, 0, "WORDS(", 0, 6)
                || e.regionMatches(true, 0, "JOIN_DISTINCT", 0, 13)
                || DocGridCountExpr.handles(e);
    }

    private static Optional<String> evalAggregate(String fn, String gridKey, String fieldKey,
                                                  Map<String, List<Map<String, String>>> grids) {
        List<Map<String, String>> rows = rowsOf(grids, gridKey);
        if ("ROW_COUNT".equals(fn)) {
            return fieldKey == null ? Optional.of(String.valueOf(rows.size())) : Optional.empty();
        }
        if (fieldKey == null) {
            return Optional.empty();
        }
        if ("COUNT_DISTINCT".equals(fn)) {
            return Optional.of(String.valueOf(rows.stream()
                    .map(row -> valueOf(row, fieldKey))
                    .filter(v -> !isBlank(v))
                    .distinct()
                    .count()));
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (Map<String, String> row : rows) {
            String raw = valueOf(row, fieldKey);
            if (isBlank(raw)) {
                continue;
            }
            try {
                sum = sum.add(new BigDecimal(raw.trim().replace(",", "")));
            } catch (NumberFormatException ignored) {
                // ô không phải số không góp vào tổng — như FE (Number.isFinite)
            }
        }
        return Optional.of(plain(sum));
    }

    private static List<Map<String, String>> rowsOf(Map<String, List<Map<String, String>>> grids, String gridKey) {
        for (Map.Entry<String, List<Map<String, String>>> entry : grids.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(gridKey)) {
                return entry.getValue() == null ? List.of() : entry.getValue();
            }
        }
        return List.of();
    }

    private static String valueOf(Map<String, String> row, String fieldKey) {
        if (row == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : row.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(fieldKey)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String plain(BigDecimal value) {
        return value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString();
    }

    // ==== tiện ích ngữ cảnh ====

    private static Map<String, String> caseInsensitive(Map<String, String> source) {
        Map<String, String> ctx = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (source != null) {
            source.forEach((k, v) -> {
                if (k != null) {
                    ctx.put(k, v);
                }
            });
        }
        return ctx;
    }

    private static void putIfBlank(Map<String, String> ctx, String key, String value) {
        if (isBlank(ctx.get(key)) && !isBlank(value)) {
            ctx.put(key, value);
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    // ==== tokenizer + parser ====

    private static List<Token> tokenize(String expr) {
        Matcher string = STRING_TOKEN.matcher(expr);
        Matcher numberOp = NUMBER_OP_TOKEN.matcher(expr);
        Matcher word = WORD_TOKEN.matcher(expr);
        List<Token> out = new ArrayList<>();
        int pos = 0;
        while (pos < expr.length()) {
            Matcher m = firstMatching(pos, expr.length(), string, numberOp, word);
            if (m == null) {
                if (expr.substring(pos).isBlank()) {
                    break;
                }
                throw new IllegalArgumentException("không đọc được tại \"" + expr.substring(pos) + "\"");
            }
            pos = m.end();
            out.add(toToken(m));
        }
        return out;
    }

    /** Matcher đầu tiên (theo thứ tự) khớp ngay tại {@code pos}; {@code null} nếu không có. */
    private static Matcher firstMatching(int pos, int end, Matcher... matchers) {
        for (Matcher m : matchers) {
            m.region(pos, end);
            if (m.lookingAt()) {
                return m;
            }
        }
        return null;
    }

    /**
     * Nhóm bắt của {@link #STRING_TOKEN}: 1 ruột chuỗi. Của {@link #NUMBER_OP_TOKEN}: 1 số · 2 toán tử.
     * Của {@link #WORD_TOKEN}: 1 ( ) , · 2 định danh.
     */
    private static Token toToken(Matcher m) {
        if (m.pattern() == STRING_TOKEN) {
            return new Token(Kind.STR, m.group(1).replace("''", "'"));
        }
        if (m.pattern() == NUMBER_OP_TOKEN) {
            if (m.group(1) != null) {
                return new Token(Kind.STR, m.group(1));
            }
            return new Token(Kind.OP, "<>".equals(m.group(2)) ? "!=" : m.group(2));
        }
        if (m.group(1) != null) {
            return switch (m.group(1)) {
                case "(" -> new Token(Kind.LP, "(");
                case ")" -> new Token(Kind.RP, ")");
                default -> new Token(Kind.COMMA, ",");
            };
        }
        return new Token(Kind.ID, m.group(2));
    }

    private static final class Parser {
        private final List<Token> tokens;
        private final Map<String, String> ctx;
        private int i;

        Parser(List<Token> tokens, Map<String, String> ctx) {
            this.tokens = tokens;
            this.ctx = ctx;
        }

        boolean parse() {
            boolean v = expr();
            if (i < tokens.size()) {
                throw new IllegalArgumentException("thừa ký hiệu cuối biểu thức");
            }
            return v;
        }

        private boolean peekWord(String word) {
            return i < tokens.size() && tokens.get(i).kind() == Kind.ID
                    && tokens.get(i).value().equalsIgnoreCase(word);
        }

        private Token expect(Kind kind) {
            Token tk = i < tokens.size() ? tokens.get(i) : null;
            i++;
            if (tk == null || tk.kind() != kind) {
                throw new IllegalArgumentException("thiếu " + kind);
            }
            return tk;
        }

        // Không dùng toán tử đoản mạch: phải đọc hết token của vế phải để con trỏ đi đúng.
        private boolean expr() {
            boolean v = term();
            while (peekWord("OR")) {
                i++;
                boolean rhs = term();
                v = rhs || v;
            }
            return v;
        }

        private boolean term() {
            boolean v = factor();
            while (peekWord("AND")) {
                i++;
                boolean rhs = factor();
                v = rhs && v;
            }
            return v;
        }

        private boolean factor() {
            if (peekWord("NOT")) {
                i++;
                return !factor();
            }
            if (peekWord("TRUE") || peekWord("FALSE")) {
                return "TRUE".equalsIgnoreCase(tokens.get(i++).value());
            }
            if (i < tokens.size() && tokens.get(i).kind() == Kind.LP) {
                i++;
                boolean v = expr();
                expect(Kind.RP);
                return v;
            }
            String key = expect(Kind.ID).value();
            String raw = ctx.get(key);
            String actual = raw == null || raw.isBlank() ? "" : raw;
            boolean negate = peekWord("NOT");
            if (negate) {
                i++;
            }
            if (peekWord("IN")) {
                i++;
                expect(Kind.LP);
                List<String> list = new ArrayList<>(Collections.singletonList(expect(Kind.STR).value()));
                while (i < tokens.size() && tokens.get(i).kind() == Kind.COMMA) {
                    i++;
                    list.add(expect(Kind.STR).value());
                }
                expect(Kind.RP);
                return list.contains(actual) != negate;
            }
            if (peekWord("LIKE")) {
                i++;
                return likeMatches(actual, expect(Kind.STR).value()) != negate;
            }
            String op = expect(Kind.OP).value();
            String expected = expect(Kind.STR).value();
            return "=".equals(op) == actual.equals(expected);
        }
    }
}
