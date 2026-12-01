package com.fis.report.utils;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Kỳ vọng lấy từ hành vi {@code SimpleDateFormat} (lenient) mà parser này thay thế. */
class ReportDateParamParserTest {

    private static LocalDateTime local(java.util.Date d) {
        return LocalDateTime.ofInstant(d.toInstant(), ZoneId.systemDefault());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "05/01/2026          | dd/MM/yyyy          | 2026-01-05T00:00",
            "5/1/2026            | dd/MM/yyyy          | 2026-01-05T00:00",
            "05/01/2026 10:30    | dd/MM/yyyy          | 2026-01-05T00:00",
            "32/01/2026          | dd/MM/yyyy          | 2026-02-01T00:00",
            "2026-03-09          | yyyy-MM-dd          | 2026-03-09T00:00",
            "09/03/2026 14:05:07 | dd/MM/yyyy HH:mm:ss | 2026-03-09T14:05:07",
            "05/01/2026          | ''                  | 2026-01-05T00:00",
            "05/2026             | MM/yyyy             | 2026-05-01T00:00",
            "2026                | yyyy                | 2026-01-01T00:00",
            "05/01/2026 02:30    | dd/MM/yyyy hh:mm    | 2026-01-05T02:30",
            "05/01/2026 02:30 PM | dd/MM/yyyy hh:mm a  | 2026-01-05T14:30",
    })
    void parsesLikeLenientSimpleDateFormat(String text, String pattern, String expected) {
        assertThat(local(ReportDateParamParser.parse(text, pattern))).isEqualTo(LocalDateTime.parse(expected));
    }

    @Test
    void nullPatternFallsBackToDefault() {
        assertThat(local(ReportDateParamParser.parse("05/01/2026", null))).isEqualTo(LocalDateTime.parse("2026-01-05T00:00"));
    }

    @Test
    void offsetInTextIsHonoured() {
        java.util.Date d = ReportDateParamParser.parse("2026-01-05T10:00:00Z", "yyyy-MM-dd'T'HH:mm:ssX");
        assertThat(d.toInstant()).isEqualTo(java.time.Instant.parse("2026-01-05T10:00:00Z"));
    }

    @Test
    void rejectsTextNotMatchingPattern() {
        assertThatThrownBy(() -> ReportDateParamParser.parse("2026-01-05", "dd/MM/yyyy"))
                .isInstanceOf(DateTimeParseException.class);
        assertThatThrownBy(() -> ReportDateParamParser.parse("abc", null))
                .isInstanceOf(DateTimeParseException.class);
    }
}
