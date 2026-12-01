package com.fis.inventory.constants;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Mã theo sheet BA "Danh mục dùng chung": đọc cả mã cũ lẫn mới, ghi mã mới. */
class SheetCodesTest {

    @Test
    void applyScopeNormalizesLegacyAndKeepsNew() {
        assertThat(QualityApplyScope.normalize("NhapHang")).isEqualTo("0");
        assertThat(QualityApplyScope.normalize("xuathang")).isEqualTo("1");
        assertThat(QualityApplyScope.normalize("0")).isEqualTo("0");
        assertThat(QualityApplyScope.normalize(" ")).isNull();
    }

    @Test
    void applyScopeCodesOfCoversBothSpellingsForFilteringAndLookup() {
        assertThat(QualityApplyScope.codesOf("0")).containsExactly("0", "NhapHang");
        assertThat(QualityApplyScope.codesOf("XuatHang")).containsExactly("1", "XuatHang");
        assertThat(QualityApplyScope.codesOf(null)).isEmpty();
    }

    @Test
    void logStatusLegacyMapsToNewCodes() {
        assertThat(PreservationCodes.LogStatus.ALIAS.normalize("chua-mo")).isEqualTo("2");
        assertThat(PreservationCodes.LogStatus.ALIAS.normalize("da-mo")).isEqualTo("1");
        assertThat(PreservationCodes.LogStatus.ALIAS.normalize("da-dong")).isEqualTo("0");
        assertThat(PreservationCodes.LogStatus.ALIAS.is("da-dong", PreservationCodes.LogStatus.CLOSED)).isTrue();
        assertThat(PreservationCodes.LogStatus.ALIAS.is("1", PreservationCodes.LogStatus.CLOSED)).isFalse();
    }

    @Test
    void checkTypeAndIncidentScopeLegacyMapToNewCodes() {
        assertThat(PreservationCodes.CheckType.ALIAS.normalize("THANG")).isEqualTo("2");
        assertThat(PreservationCodes.CheckType.ALIAS.is("DOT_XUAT", PreservationCodes.CheckType.ADHOC)).isTrue();
        assertThat(PreservationCodes.CheckType.ALIAS.is("5", PreservationCodes.CheckType.ADHOC)).isTrue();
        assertThat(PreservationCodes.CheckType.ALIAS.is("NAM", PreservationCodes.CheckType.ADHOC)).isFalse();
        assertThat(PreservationCodes.IncidentScope.ALIAS.normalize("IN_AUTHORITY")).isEqualTo("0");
        assertThat(PreservationCodes.IncidentScope.ALIAS.normalize("OUT_AUTHORITY")).isEqualTo("1");
    }
}
