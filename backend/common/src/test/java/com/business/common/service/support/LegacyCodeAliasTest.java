package com.business.common.service.support;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LegacyCodeAliasTest {

    private final LegacyCodeAlias alias = LegacyCodeAlias.of("da-dong", "0", "da-mo", "1", "chua-mo", "2");

    @Test
    void normalizeMapsLegacyToNewKeepsNewAndIgnoresCaseOfLegacy() {
        assertThat(alias.normalize("da-mo")).isEqualTo("1");
        assertThat(alias.normalize(" DA-DONG ")).isEqualTo("0");
        assertThat(alias.normalize("2")).isEqualTo("2");
        assertThat(alias.normalize("x-la")).isEqualTo("x-la");
        assertThat(alias.normalize("  ")).isNull();
        assertThat(alias.normalize(null)).isNull();
    }

    @Test
    void isComparesByMeaning() {
        assertThat(alias.is("da-dong", "0")).isTrue();
        assertThat(alias.is("0", "0")).isTrue();
        assertThat(alias.is("da-mo", "0")).isFalse();
        assertThat(alias.is(null, "0")).isFalse();
    }

    @Test
    void codesOfReturnsNewCodeFirstThenLegacySpellings() {
        assertThat(alias.codesOf("chua-mo")).containsExactly("2", "chua-mo");
        assertThat(alias.codesOf("2")).containsExactly("2", "chua-mo");
        assertThat(alias.codesOf("lạ")).containsExactly("lạ");
        assertThat(alias.codesOf("")).isEqualTo(List.of());
    }
}
