package com.fis.report.service.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/** Field DATA_DATE của dòng ⇒ cột REPORT_INSTANCE_ATTR.DATA_DATE (cắt giờ). */
class ReportInstanceAttrDataDateTest {

    private static final Timestamp DAY = Timestamp.valueOf("2026-10-16 00:00:00");

    @Test
    void docDuocCacKieuNgayVaCatGio() {
        assertThat(ReportInstanceAttrWriter.dataDate(Timestamp.valueOf("2026-10-16 13:45:00"))).isEqualTo(DAY);
        assertThat(ReportInstanceAttrWriter.dataDate(java.sql.Date.valueOf("2026-10-16"))).isEqualTo(DAY);
        assertThat(ReportInstanceAttrWriter.dataDate(LocalDate.of(2026, 10, 16))).isEqualTo(DAY);
        assertThat(ReportInstanceAttrWriter.dataDate(LocalDateTime.of(2026, 10, 16, 8, 0))).isEqualTo(DAY);
        assertThat(ReportInstanceAttrWriter.dataDate("2026-10-16T08:00:00")).isEqualTo(DAY);
    }

    @Test
    void khongCoHoacKhongDocDuocThiNull() {
        assertThat(ReportInstanceAttrWriter.dataDate(null)).isNull();
        assertThat(ReportInstanceAttrWriter.dataDate("16/10/2026")).isNull();
        assertThat(ReportInstanceAttrWriter.dataDate(42)).isNull();
    }
}
