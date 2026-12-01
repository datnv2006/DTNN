package com.fis.configengine.service.validation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Công thức theo dòng của cột lưới: {@code DEFAULT_EXPR} gồm số, FIELD_KEY cùng dòng, {@code + - * /} và ngoặc,
 * vd Thành tiền = {@code COST_QTY * COST_PRICE} — bản đối xứng của {@code evaluateRowFormula} bên FE.
 *
 * <p>Ô tham gia để trống coi là 0, nhưng mọi ô tham gia đều trống thì kết quả rỗng (dòng chưa nhập gì).
 * Chia cho 0 hoặc công thức hỏng ⇒ rỗng.</p>
 */
public final class DocRowFormula {

    private static final Pattern TOKEN = Pattern.compile("\\s*(?:(\\d+(?:\\.\\d+)?)|([A-Za-z_]\\w*)|([-+*/()]))");
    private static final String OPERATORS = "+-*/";
    private static final int DIVIDE_SCALE = 6;

    private DocRowFormula() {
    }

    /** Có toán tử số học và đọc được hết theo ngữ pháp trên — ROW_COUNT(...), TODAY, hằng… không phải công thức. */
    public static boolean isFormula(String expr) {
        List<String> tokens = tokenize(expr);
        if (tokens == null || tokens.stream().noneMatch(t -> t.length() == 1 && OPERATORS.contains(t))) {
            return false;
        }
        try {
            new Parser(tokens, Map.of()).parse();
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static Optional<BigDecimal> eval(String expr, Map<String, String> row) {
        List<String> tokens = tokenize(expr);
        if (tokens == null || tokens.isEmpty()) {
            return Optional.empty();
        }
        try {
            Parser parser = new Parser(tokens, row == null ? Map.of() : row);
            BigDecimal value = parser.parse();
            if (value == null || (parser.fieldCount > 0 && !parser.anyValue)) {
                return Optional.empty();
            }
            return Optional.of(value);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static List<String> tokenize(String expr) {
        if (expr == null || expr.isBlank()) {
            return List.of();
        }
        Matcher m = TOKEN.matcher(expr);
        List<String> out = new ArrayList<>();
        int pos = 0;
        while (pos < expr.length()) {
            m.region(pos, expr.length());
            if (!m.lookingAt()) {
                return expr.substring(pos).isBlank() ? out : null;
            }
            pos = m.end();
            for (int g = 1; g <= 3; g++) {
                if (m.group(g) != null) {
                    out.add(m.group(g));
                    break;
                }
            }
        }
        return out;
    }

    private static final class Parser {
        private final List<String> tokens;
        private final Map<String, String> row;
        private int i;
        private int fieldCount;
        private boolean anyValue;

        Parser(List<String> tokens, Map<String, String> row) {
            this.tokens = tokens;
            this.row = row;
        }

        /** {@code null} = chia cho 0. */
        BigDecimal parse() {
            BigDecimal v = expr();
            if (i < tokens.size()) {
                throw new IllegalArgumentException("thừa ký hiệu cuối công thức");
            }
            return v;
        }

        private boolean peek(String t) {
            return i < tokens.size() && tokens.get(i).equals(t);
        }

        private BigDecimal expr() {
            BigDecimal v = term();
            while (peek("+") || peek("-")) {
                boolean plus = "+".equals(tokens.get(i++));
                BigDecimal rhs = term();
                v = addOrSubtract(v, rhs, plus);
            }
            return v;
        }

        /** {@code null} (chia cho 0 ở vế nào đó) thì cả biểu thức là null. */
        private static BigDecimal addOrSubtract(BigDecimal v, BigDecimal rhs, boolean plus) {
            if (v == null || rhs == null) {
                return null;
            }
            return plus ? v.add(rhs) : v.subtract(rhs);
        }

        private BigDecimal term() {
            BigDecimal v = factor();
            while (peek("*") || peek("/")) {
                boolean times = "*".equals(tokens.get(i++));
                BigDecimal rhs = factor();
                if (v == null || rhs == null) {
                    v = null;
                } else if (times) {
                    v = v.multiply(rhs);
                } else {
                    v = rhs.signum() == 0 ? null : v.divide(rhs, DIVIDE_SCALE, RoundingMode.HALF_UP);
                }
            }
            return v;
        }

        private BigDecimal factor() {
            if (i >= tokens.size()) {
                throw new IllegalArgumentException("thiếu toán hạng");
            }
            String t = tokens.get(i++);
            if ("-".equals(t)) {
                BigDecimal v = factor();
                return v == null ? null : v.negate();
            }
            if ("(".equals(t)) {
                BigDecimal v = expr();
                if (!peek(")")) {
                    throw new IllegalArgumentException("thiếu ngoặc đóng");
                }
                i++;
                return v;
            }
            if (Character.isDigit(t.charAt(0))) {
                return new BigDecimal(t);
            }
            if (Character.isLetter(t.charAt(0)) || t.charAt(0) == '_') {
                fieldCount++;
                return fieldValue(t);
            }
            throw new IllegalArgumentException("ký hiệu lạ " + t);
        }

        private BigDecimal fieldValue(String key) {
            String raw = null;
            for (Map.Entry<String, String> e : row.entrySet()) {
                if (e.getKey() != null && e.getKey().equalsIgnoreCase(key)) {
                    raw = e.getValue();
                    break;
                }
            }
            if (raw == null || raw.isBlank()) {
                return BigDecimal.ZERO;
            }
            try {
                BigDecimal v = new BigDecimal(raw.trim().replace(",", ""));
                anyValue = true;
                return v;
            } catch (NumberFormatException e) {
                return BigDecimal.ZERO;
            }
        }
    }
}
