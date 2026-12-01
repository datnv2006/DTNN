package com.fis.feed.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** D1: số mũ/độ dài bất thường không được làm treo luồng feed. */
class FeedValueCoercerTest {

    @Test
    void d1SoMuKhongLoKhongDungSoKhongLoVaGiuNguyenChuoi() {
        for (String evil : new String[]{"1E999999999", "9E+999999999", "1E-999999999", "-1E2147483647"}) {
            Object v = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> FeedValueCoercer.fromText(evil, "NUMBER"));
            assertThat(v).isEqualTo(evil);
        }
    }

    @Test
    void d1ChuoiSoQuaDaiGiuNguyen() {
        String longDigits = "1".repeat(101);

        assertThat(FeedValueCoercer.fromText(longDigits, "NUMBER")).isEqualTo(longDigits);
        assertThat(FeedValueCoercer.fromText("1".repeat(70), "NUMBER")).isEqualTo("1".repeat(70)); // precision > 60
    }

    @Test
    void d1SoThuongVanEpDung() {
        assertThat(FeedValueCoercer.fromText("12", "NUMBER")).isEqualTo(12L);
        assertThat(FeedValueCoercer.fromText("1500000.50", "NUMBER")).isEqualTo(new BigDecimal("1500000.5"));
        assertThat(FeedValueCoercer.fromText("1E3", "NUMBER")).isEqualTo(1000L);
        assertThat(FeedValueCoercer.fromText("abc", "NUMBER")).isEqualTo("abc");
        assertThat(FeedValueCoercer.fromText("-0.001", "NUMBER")).isEqualTo(new BigDecimal("-0.001"));
    }

    @Test
    void d1SoTuOracleScaleAmLonKhongToBigInteger() {
        BigDecimal big = new BigDecimal("1E+125");

        Object v = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> FeedValueCoercer.fromDb(big));

        assertThat(v).isInstanceOf(BigDecimal.class);
        assertThat((BigDecimal) v).isEqualByComparingTo(big);
        assertThat(FeedValueCoercer.fromDb(new BigDecimal("42.000"))).isEqualTo(42L);
    }
}
