package com.fis.configengine.service.validation;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * COUNT_IF: danh sách giá trị duyệt bằng vòng lặp (không regex lặp nhóm) — phải nhận/loại đúng như regex cũ và không tràn
 * stack với chuỗi dài.
 */
class DocGridCountExprCountIfParseTest {

    private static final String NAME = "[A-Z_]\\w*";
    private static final String NAMES = NAME + "(?:\\s*+\\|\\s*+" + NAME + ")*+";
    private static final String VALUE = "'(?:[^']++|'')*+'|[\\w.-]+";
    /** Regex trước khi sửa — chuẩn đối chiếu. */
    private static final Pattern OLD_COUNT_IF = Pattern.compile(
            "^COUNT_IF\\s*\\(\\s*(" + NAMES + ")\\s*\\.\\s*(" + NAME + ")\\s*((?:,\\s*(?:" + VALUE + ")\\s*)+)\\)$",
            Pattern.CASE_INSENSITIVE);

    private static Map<String, List<Map<String, String>>> grids() {
        return Map.of("G", List.of(Map.of("F", "a'b"), Map.of("F", "1"), Map.of("F", "x"), Map.of("F", "")));
    }

    private static String eval(String expr) {
        return DocGridCountExpr.eval(expr, Map.of(), grids()).orElse("EMPTY");
    }

    @Test
    void acceptsBareQuotedAndEscapedQuoteValues() {
        assertEquals("1", eval("COUNT_IF(G.F, 1)"));
        assertEquals("2", eval("COUNT_IF(G.F, 1, 'x')"));
        assertEquals("1", eval("COUNT_IF(G.F, 'a''b')"));
        assertEquals("2", eval("count_if( g . f ,\n1 ,\t'x' )"));
    }

    @Test
    void rejectsMalformedValueLists() {
        for (String bad : List.of("COUNT_IF(G.F)", "COUNT_IF(G.F,)", "COUNT_IF(G.F, )", "COUNT_IF(G.F, 'x)",
                "COUNT_IF(G.F, 'x'y)", "COUNT_IF(G.F, 1 2)", "COUNT_IF(G.F, 1,, 2)", "COUNT_IF(G.F, 1))",
                "COUNT_IF(G.F 1)", "COUNT_IF(G.F, 'a'')", "")) {
            assertFalse(DocGridCountExpr.handles(bad), bad);
            assertEquals(Optional.empty(), DocGridCountExpr.eval(bad, Map.of(), grids()), bad);
        }
    }

    @Test
    void emptyAndNullInputsAreNotHandled() {
        assertFalse(DocGridCountExpr.handles(null));
        assertFalse(DocGridCountExpr.handles("   "));
    }

    @Test
    void matchesOldRegexOnRandomInputs() {
        String alphabet = "'',,)( a0.-_\n\t\u000B\f\r|x9";
        Random rnd = new Random(20261102L);
        for (int i = 0; i < 40000; i++) {
            StringBuilder tail = new StringBuilder();
            int len = rnd.nextInt(14);
            for (int k = 0; k < len; k++) {
                tail.append(alphabet.charAt(rnd.nextInt(alphabet.length())));
            }
            String expr = "COUNT_IF(G.F" + (rnd.nextInt(8) == 0 ? "" : ",") + tail + (rnd.nextInt(8) == 0 ? "" : ")");
            String trimmed = expr.trim();
            assertEquals(OLD_COUNT_IF.matcher(trimmed).matches(), DocGridCountExpr.handles(expr), expr);
        }
    }

    @Test
    void veryLongValueListsDoNotOverflowTheStack() {
        String many = "COUNT_IF(G.F" + ", 1".repeat(200_000) + ")";
        assertTrue(DocGridCountExpr.handles(many));
        String longQuoted = "COUNT_IF(G.F, '" + "a".repeat(500_000) + "')";
        assertTrue(DocGridCountExpr.handles(longQuoted));
        String longEscaped = "COUNT_IF(G.F, '" + "a''".repeat(200_000) + "')";
        assertTrue(DocGridCountExpr.handles(longEscaped));
        assertFalse(DocGridCountExpr.handles("COUNT_IF(G.F, '" + "a".repeat(500_000)));
    }
}
