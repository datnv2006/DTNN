package com.fis.report.utils;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReportPeriodResolverTest {

    @Test
    void resolvesMonthStartFromCombinedMonthAndYear() {
        var period = ReportPeriodResolver.resolve(Map.of("CHUKYBC", "T", "P_THANG", "09/2026"));

        assertEquals("T", period.periodType());
        assertEquals(LocalDate.of(2026, 9, 1), period.time());
    }

    @Test
    void resolvesQuarterStartFromSeparateQuarterAndYear() {
        var period = ReportPeriodResolver.resolve(Map.of("CHUKYBC", "Q", "P_QUY", "3", "P_NAM", "2026"));

        assertEquals("Q", period.periodType());
        assertEquals(LocalDate.of(2026, 7, 1), period.time());
    }

    @Test
    void resolvesYearStart() {
        var period = ReportPeriodResolver.resolve(Map.of("CHUKYBC", "N", "P_NAM", "2025"));

        assertEquals("N", period.periodType());
        assertEquals(LocalDate.of(2025, 1, 1), period.time());
    }

    @Test
    void normalizesDirectDateForAnnualPeriod() {
        var period = ReportPeriodResolver.resolve(Map.of("CHUKYBC", "N", "TIME", "2025-08-17"));

        assertEquals("N", period.periodType());
        assertEquals(LocalDate.of(2025, 1, 1), period.time());
    }

    @Test
    void resolvesMonthStartFromYearAndMonth() {
        var period = ReportPeriodResolver.resolve(Map.of("CHUKYBC", "T", "TIME", "2026-09"));

        assertEquals(LocalDate.of(2026, 9, 1), period.time());
    }

    @Test
    void resolvesQuarterStartFromQuarterAndYearText() {
        var period = ReportPeriodResolver.resolve(Map.of("CHUKYBC", "Q", "TIME", "Q3/2026"));

        assertEquals(LocalDate.of(2026, 7, 1), period.time());
    }

    @Test
    void resolvesQuarterStartFromDate() {
        var period = ReportPeriodResolver.resolve(Map.of("CHUKYBC", "Q", "TIME", "2026-11-20"));

        assertEquals(LocalDate.of(2026, 10, 1), period.time());
    }
}