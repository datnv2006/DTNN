package com.fis.report.utils;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Locale;

import org.junit.jupiter.api.Test;

class PrototypeReportFormatFactoryTest {

    private final PrototypeReportFormatFactory factory = new PrototypeReportFormatFactory();

    @Test
    void soTheoKieuPrototypeDuLocaleLaTiengViet() {
        var format = factory.createNumberFormat("#,##0.####", Locale.forLanguageTag("vi-VN"));

        assertThat(format.format(new BigDecimal("1234567.5"))).isEqualTo("1,234,567.5");
        assertThat(format.format(new BigDecimal("12.34565"))).isEqualTo("12.3457");
        assertThat(format.format(0)).isEqualTo("0");
    }
}
