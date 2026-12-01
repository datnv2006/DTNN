package com.fis.inventory.service.impl;

import org.junit.jupiter.api.Test;
import java.time.Duration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

class GoodsNameParserTest {
    private final GoodsNameParser parser = new GoodsNameParser();

    @Test
    void extractsRicePartsAndRemovesSpacesInRate() {
        assertThat(parser.split("Gạo hạt ngắn - tỷ lệ tấm 5 % - Đông - Xuân - 2025 - xuất xứ trong nước"))
                .isEqualTo(new GoodsNameParser.Parts("Gạo hạt ngắn", "5%", "Đông - Xuân", 2025, "trong nước"));
    }

    @Test
    void keepsFallbackTextAndLastRecognizedPart() {
        assertThat(parser.split("Muối - 2024 - 2025 - xuất xứ - tấm không có số"))
                .isEqualTo(new GoodsNameParser.Parts("Muối", "tấm không có số", null, 2025, "xuất xứ"));
        assertThat(parser.split("Máy phát điện - xuất xứ Nhật Bản - 2026"))
                .isEqualTo(new GoodsNameParser.Parts("Máy phát điện", null, null, 2026, "Nhật Bản"));
    }

    @Test
    void handlesEmptyPartsAndChoosesFirstCompletePercentage() {
        assertThat(parser.split(null)).isEqualTo(GoodsNameParser.Parts.empty());
        assertThat(parser.split(" - - ")).isEqualTo(GoodsNameParser.Parts.empty());
        assertThat(parser.split("Gạo - tấm 123x 45 % và 9% - 2026").brokenRate()).isEqualTo("45%");
    }

    @Test
    void longDigitSequenceWithoutPercentageDoesNotBacktrackQuadratically() {
        String part = "tấm " + "9".repeat(30000);
        assertTimeout(Duration.ofSeconds(2), () -> assertThat(parser.split("Gạo - " + part).brokenRate()).isEqualTo(part));
    }

    @Test
    void skipsIncompleteNumbersAndPreservesAsciiWhitespaceRules() {
        assertThat(parser.split("Gạo - tấm 12 34\t\f %").brokenRate()).isEqualTo("34%");
        assertThat(parser.split("Gạo - tấm 123x 45 %").brokenRate()).isEqualTo("45%");
        assertThat(parser.split("Gạo - tấm 5\u00a0%").brokenRate()).isEqualTo("tấm 5\u00a0%");
    }

    @Test
    void longInvalidNumberAndSpacesStillFindsTheNextCompletePercentage() {
        String part = "tấm " + "9".repeat(30000) + " ".repeat(30000) + "x 5 %";
        assertTimeout(Duration.ofSeconds(2), () -> assertThat(parser.split("Gạo - " + part).brokenRate()).isEqualTo("5%"));
    }
}
