package com.fis.configengine.service.impl;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/** Số trên bản in luôn theo vi-VN (1.234,50), bất kể locale mặc định của JVM/container. */
class DocTemplateRenderNumberFormatTest {

    @Test
    void formatsViVnSeparatorsEvenWhenJvmLocaleIsUs() {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.US);
        try {
            assertThat(DocTemplateRenderServiceImpl.formatNumber("#,##0", new BigDecimal("2000"))).isEqualTo("2.000");
            assertThat(DocTemplateRenderServiceImpl.formatNumber("#,##0.00", new BigDecimal("1234.5")))
                    .isEqualTo("1.234,50");
        } finally {
            Locale.setDefault(original);
        }
    }
}
