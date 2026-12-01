package com.fis.category.repository.partner;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** Khoá sắp ngày lô của stock-lots: mọi kiểu ngày thường gặp đều ra Instant; kiểu lạ ra null (có WARN). */
class PartnerStockInstantOfTest {

    private static final Instant DAY = Instant.parse("2026-10-31T00:00:00Z");

    @Test
    void knownTypes() {
        assertThat(PartnerStockRepository.instantOf(java.sql.Timestamp.from(DAY))).isEqualTo(DAY);
        assertThat(PartnerStockRepository.instantOf(java.sql.Date.valueOf("2026-10-31")))
                .isEqualTo(java.sql.Date.valueOf("2026-10-31").toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC));
        assertThat(PartnerStockRepository.instantOf(LocalDateTime.of(2026, 10, 31, 0, 0))).isEqualTo(DAY);
        assertThat(PartnerStockRepository.instantOf(LocalDate.of(2026, 10, 31))).isEqualTo(DAY);
        assertThat(PartnerStockRepository.instantOf(OffsetDateTime.of(2026, 10, 31, 7, 0, 0, 0, ZoneOffset.ofHours(7))))
                .isEqualTo(DAY);
    }

    @Test
    void isoStrings() {
        assertThat(PartnerStockRepository.instantOf("2026-10-31T00:00:00Z")).isEqualTo(DAY);
        assertThat(PartnerStockRepository.instantOf("2026-10-31 00:00:00")).isEqualTo(DAY);
        assertThat(PartnerStockRepository.instantOf("2026-10-31")).isEqualTo(DAY);
    }

    @Test
    void nullAndUnknownGiveNull() {
        assertThat(PartnerStockRepository.instantOf(null)).isNull();
        assertThat(PartnerStockRepository.instantOf("not a date")).isNull();
        assertThat(PartnerStockRepository.instantOf(42)).isNull();
    }
}
