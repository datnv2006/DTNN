package com.fis.configengine.service.validation;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Đọc ngày ISO tách 2 vế (ngày / giờ) phải nhận đúng như regex một khối trước đây. */
class DocDateValuesIsoParseTest {

    /** Regex trước khi sửa — chuẩn đối chiếu. */
    private static final Pattern OLD_ISO = Pattern.compile(
            "(\\d{4})-(\\d{2})-(\\d{2})(?:[T ](\\d{2}):(\\d{2})(?::(\\d{2})(?:\\.\\d+)?)?)?");

    @Test
    void parsesDateOnlyDateTimeSecondsAndFraction() {
        DocDateValues.DateValue d = DocDateValues.parse("2026-11-02");
        assertEquals(LocalDateTime.of(2026, 11, 2, 0, 0), d.at());
        assertFalse(d.time());
        assertEquals(LocalDateTime.of(2026, 11, 2, 9, 5), DocDateValues.parse("2026-11-02T09:05").at());
        assertEquals(LocalDateTime.of(2026, 11, 2, 9, 5, 7), DocDateValues.parse(" 2026-11-02 09:05:07 ").at());
        DocDateValues.DateValue f = DocDateValues.parse("2026-11-02T09:05:07.123");
        assertEquals(LocalDateTime.of(2026, 11, 2, 9, 5, 7), f.at());
        assertTrue(f.time());
    }

    @Test
    void vietnameseFormatStillWorks() {
        assertEquals(LocalDateTime.of(2026, 11, 2, 9, 5), DocDateValues.parse("02/11/2026 09:05").at());
        assertEquals(LocalDateTime.of(2026, 11, 2, 0, 0), DocDateValues.parse("02/11/2026").at());
    }

    @Test
    void rejectsEmptyShortWrongSeparatorAndImpossibleDates() {
        for (String bad : new String[] {null, "", "2026-11", "2026-11-0", "2026-11-02X09:05", "2026-11-02T9:05",
                "2026-11-02T09:05:", "2026-11-02T09:05:07.", "2026-11-02T", "2026-02-31", "2026-11-02T25:00", "abc"}) {
            assertThrows(DocDateValues.InvalidDateException.class, () -> DocDateValues.parse(bad), String.valueOf(bad));
        }
    }

    @Test
    void veryLongInputIsRejectedWithoutError() {
        assertThrows(DocDateValues.InvalidDateException.class, () -> DocDateValues.parse("2026-11-02T" + "1".repeat(300_000)));
        assertThrows(DocDateValues.InvalidDateException.class, () -> DocDateValues.parse("9".repeat(300_000)));
    }

    @Test
    void acceptsExactlyWhatTheOldRegexAccepted() {
        String alphabet = "0123456789-T :.xZ";
        Random rnd = new Random(20261102L);
        for (int i = 0; i < 40000; i++) {
            StringBuilder s = new StringBuilder();
            if (rnd.nextInt(3) > 0) {
                s.append("2026-1").append(rnd.nextInt(3)).append('-').append(rnd.nextInt(3)).append(rnd.nextInt(10));
            }
            int len = rnd.nextInt(14);
            for (int k = 0; k < len; k++) {
                s.append(alphabet.charAt(rnd.nextInt(alphabet.length())));
            }
            String text = s.toString();
            Matcher old = OLD_ISO.matcher(text.trim());
            boolean oldIso = old.matches();
            LocalDateTime expected = null;
            if (oldIso) {
                try {
                    expected = oldValue(old);
                } catch (java.time.DateTimeException e) {
                    expected = null;
                }
            }
            LocalDateTime actual;
            try {
                actual = DocDateValues.parse(text).at();
            } catch (DocDateValues.InvalidDateException e) {
                actual = null;
            }
            assertEquals(expected, actual, text);
        }
    }

    private static LocalDateTime oldValue(Matcher m) {
        java.time.LocalDate date = java.time.LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)));
        if (m.group(4) == null) {
            return date.atStartOfDay();
        }
        return date.atTime(Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)),
                m.group(6) == null ? 0 : Integer.parseInt(m.group(6)));
    }
}
