package com.fis.configengine.service.validation;

import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tính {@code VISIBLE_WHEN} phía backend — CÙNG ngữ pháp với {@code evaluateVisibleWhen} của FE
 * ({@code document-field-dependency.util.ts}) để hai phía thống nhất ô/lưới nào đang hiện.
 *
 * <p>expr := term (OR term)* · term := factor (AND factor)* · factor := NOT factor | (expr) | cmp | TRUE | FALSE
 * · cmp := KEY (= | != | &lt;&gt;) literal | KEY [NOT] IN (literal, ...). So sánh theo chuỗi, ô trống = ''.
 */
@Slf4j
public final class VisibleWhenEvaluator {

    // Mỗi loại token một regex, thử theo đúng thứ tự dưới đây
    private static final Pattern SPACES = Pattern.compile("\\s*");
    private static final Pattern STRING = Pattern.compile("'([^']*+(?:''[^']*+)*+)'");
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:\\.\\d+)?");
    private static final Pattern OPERATOR = Pattern.compile("!=|<>|=");
    private static final Pattern PUNCT = Pattern.compile("[(),]");
    private static final Pattern IDENT = Pattern.compile("[A-Za-z_][\\w.]*");

    private enum Kind { STR, OP, LP, RP, COMMA, ID }

    private record Token(Kind kind, String value) {
    }

    private record Match(Token token, int end) {
    }

    private VisibleWhenEvaluator() {
    }

    /** Rỗng ⇒ hiện. Biểu thức hỏng ⇒ HIỆN và cảnh báo, giống FE. */
    public static boolean evaluate(String expr, Map<String, String> values) {
        if (expr == null || expr.isBlank()) {
            return true;
        }
        try {
            return new Parser(tokenize(expr), values == null ? Map.of() : values).parse();
        } catch (IllegalArgumentException e) {
            log.warn("Bỏ qua VISIBLE_WHEN không hợp lệ: {} ({})", expr, e.getMessage());
            return true;
        }
    }

    private static List<Token> tokenize(String expr) {
        List<Token> tokens = new ArrayList<>();
        int pos = 0;
        while (pos < expr.length()) {
            Match match = matchAt(expr, pos);
            if (match == null) {
                if (expr.substring(pos).isBlank()) {
                    break;
                }
                throw new IllegalArgumentException("không đọc được tại \"" + expr.substring(pos) + "\"");
            }
            pos = match.end();
            tokens.add(match.token());
        }
        return tokens;
    }

    /** Token đầu tiên sau khoảng trắng tính từ {@code pos}; null = không đọc được. */
    private static Match matchAt(String expr, int pos) {
        Matcher spaces = SPACES.matcher(expr).region(pos, expr.length());
        int start = spaces.lookingAt() ? spaces.end() : pos;
        Matcher m = lookingAt(STRING, expr, start);
        if (m != null) {
            return new Match(new Token(Kind.STR, m.group(1).replace("''", "'")), m.end());
        }
        m = lookingAt(NUMBER, expr, start);
        if (m != null) {
            return new Match(new Token(Kind.STR, m.group()), m.end());
        }
        m = lookingAt(OPERATOR, expr, start);
        if (m != null) {
            return new Match(new Token(Kind.OP, "<>".equals(m.group()) ? "!=" : m.group()), m.end());
        }
        m = lookingAt(PUNCT, expr, start);
        if (m != null) {
            return new Match(punctToken(m.group()), m.end());
        }
        m = lookingAt(IDENT, expr, start);
        return m != null ? new Match(new Token(Kind.ID, m.group()), m.end()) : null;
    }

    private static Matcher lookingAt(Pattern pattern, String expr, int start) {
        Matcher m = pattern.matcher(expr).region(start, expr.length());
        return m.lookingAt() ? m : null;
    }

    private static Token punctToken(String punct) {
        return switch (punct) {
            case "(" -> new Token(Kind.LP, "(");
            case ")" -> new Token(Kind.RP, ")");
            default -> new Token(Kind.COMMA, ",");
        };
    }

    private static final class Parser {
        private final List<Token> tokens;
        private final Map<String, String> values;
        private int i;

        private Parser(List<Token> tokens, Map<String, String> values) {
            this.tokens = tokens;
            this.values = values;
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
                    && tokens.get(i).value().toUpperCase(Locale.ROOT).equals(word);
        }

        private boolean peek(Kind kind) {
            return i < tokens.size() && tokens.get(i).kind() == kind;
        }

        private Token expect(Kind kind) {
            if (!peek(kind)) {
                throw new IllegalArgumentException("thiếu " + kind);
            }
            return tokens.get(i++);
        }

        private boolean expr() {
            boolean v = term();
            while (peekWord("OR")) {
                i++;
                v = term() || v;
            }
            return v;
        }

        private boolean term() {
            boolean v = factor();
            while (peekWord("AND")) {
                i++;
                v = factor() && v;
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
            if (peek(Kind.LP)) {
                i++;
                boolean v = expr();
                expect(Kind.RP);
                return v;
            }
            String key = expect(Kind.ID).value();
            String actual = values.get(key);
            if (actual == null) {
                actual = values.get(key.toUpperCase(Locale.ROOT));
            }
            String actualStr = actual == null || actual.isBlank() ? "" : actual;
            boolean negate = peekWord("NOT");
            if (negate) {
                i++;
            }
            if (peekWord("IN")) {
                i++;
                expect(Kind.LP);
                List<String> list = new ArrayList<>();
                list.add(expect(Kind.STR).value());
                while (peek(Kind.COMMA)) {
                    i++;
                    list.add(expect(Kind.STR).value());
                }
                expect(Kind.RP);
                return list.contains(actualStr) != negate;
            }
            String op = expect(Kind.OP).value();
            String expected = expect(Kind.STR).value();
            return "=".equals(op) ? actualStr.equals(expected) : !actualStr.equals(expected);
        }
    }
}
