package com.fis.configengine.service.validation;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code KEY [NOT] LIKE 'mẫu'}: chỉ {@code %} là đại diện, khớp toàn chuỗi, phân biệt hoa/thường, {@code _} nguyên văn. */
class DocFieldExpressionEvaluatorLikeTest {

    private static boolean when(String expr, String key, String value) {
        return DocFieldExpressionEvaluator.matchesStrict(expr, Map.of(key, value));
    }

    @Test
    void percentAtTheEndMiddleStartAndAlone() {
        assertThat(when("PROCESS_KEY LIKE 'NHAP_VT_%'", "PROCESS_KEY", "NHAP_VT_DTHAU")).isTrue();
        assertThat(when("PROCESS_KEY LIKE 'NHAP_VT_%'", "PROCESS_KEY", "NHAP_LTM_DTHAU")).isFalse();
        assertThat(when("K LIKE '%_DTHAU'", "K", "NHAP_VT_DTHAU")).isTrue();
        assertThat(when("K LIKE 'NHAP%DTHAU'", "K", "NHAP_VT_DTHAU")).isTrue();
        assertThat(when("K LIKE 'NHAP%DTHAU'", "K", "NHAP_VT_KHAC")).isFalse();
        assertThat(when("K LIKE '%'", "K", "bất kỳ")).isTrue();
        assertThat(when("K LIKE '%%'", "K", "x")).isTrue();
    }

    @Test
    void percentMatchesZeroCharactersAndNewlines() {
        assertThat(when("K LIKE 'AB%'", "K", "AB")).isTrue();
        assertThat(when("K LIKE 'A%B'", "K", "A\nxx\nB")).isTrue();
    }

    @Test
    void wholeStringAndCaseSensitiveLikeEquals() {
        assertThat(when("K LIKE 'NHAP'", "K", "NHAP_VT")).isFalse();
        assertThat(when("K LIKE 'NHAP'", "K", "NHAP")).isTrue();
        assertThat(when("K LIKE 'nhap_%'", "K", "NHAP_VT")).isFalse();
    }

    @Test
    void underscoreAndRegexCharactersAreLiteral() {
        assertThat(when("K LIKE 'A_C'", "K", "A_C")).isTrue();
        assertThat(when("K LIKE 'A_C'", "K", "ABC")).isFalse();
        assertThat(when("K LIKE 'a.c%'", "K", "a.cxyz")).isTrue();
        assertThat(when("K LIKE 'a.c%'", "K", "abcxyz")).isFalse();
        assertThat(when("K LIKE '(x)[y]+%'", "K", "(x)[y]+tail")).isTrue();
        assertThat(when("K LIKE 'a\\%'", "K", "a\\z")).isTrue(); // không có escape: '\' là ký tự thường, % vẫn là đại diện
    }

    @Test
    void notLikeAndCombinations() {
        assertThat(when("K NOT LIKE 'NHAP_VT_%'", "K", "NHAP_LTM_X")).isTrue();
        assertThat(when("K NOT LIKE 'NHAP_VT_%'", "K", "NHAP_VT_X")).isFalse();
        var ctx = Map.of("K", "NHAP_VT_KHAC", "DIRECTION", "IMPORT");
        assertThat(DocFieldExpressionEvaluator.matchesStrict("K LIKE 'NHAP_VT_%' AND DIRECTION = 'IMPORT'", ctx)).isTrue();
        assertThat(DocFieldExpressionEvaluator.matchesStrict("K LIKE 'X%' OR DIRECTION = 'IMPORT'", ctx)).isTrue();
        assertThat(DocFieldExpressionEvaluator.matchesStrict("K LIKE 'X%' AND DIRECTION = 'IMPORT'", ctx)).isFalse();
    }

    @Test
    void emptyOrMissingValueBehavesLikeEquals() {
        assertThat(DocFieldExpressionEvaluator.matchesStrict("K LIKE '%'", Map.of())).isTrue();
        assertThat(DocFieldExpressionEvaluator.matchesStrict("K LIKE 'A%'", Map.of())).isFalse();
        assertThat(DocFieldExpressionEvaluator.matchesStrict("K NOT LIKE 'A%'", Map.of("K", "  "))).isTrue();
    }

    @Test
    void brokenLikeSyntaxDoesNotMatchStrictly() {
        assertThat(DocFieldExpressionEvaluator.matchesStrict("K LIKE", Map.of("K", "A"))).isFalse();
        assertThat(DocFieldExpressionEvaluator.matchesStrict("K LIKE A%", Map.of("K", "A"))).isFalse();
        assertThat(DocFieldExpressionEvaluator.matchesStrict("K LIKE 'A%", Map.of("K", "A"))).isFalse();
    }
}
