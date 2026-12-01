package com.business.common.service.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SheetLegacyCodesTest {

    @Test
    void dataTypeNormalizesEveryOldSpellingToNewCode() {
        assertThat(SheetLegacyCodes.DataType.normalize("NUMBER")).isEqualTo("SO");
        assertThat(SheetLegacyCodes.DataType.normalize("số")).isEqualTo("SO");
        assertThat(SheetLegacyCodes.DataType.normalize("text")).isEqualTo("CHUOI");
        assertThat(SheetLegacyCodes.DataType.normalize("Chuỗi")).isEqualTo("CHUOI");
        assertThat(SheetLegacyCodes.DataType.normalize("ngày")).isEqualTo("DATE");
        assertThat(SheetLegacyCodes.DataType.normalize("BOOL")).isEqualTo("YES/NO");
        assertThat(SheetLegacyCodes.DataType.normalize("Có/Không")).isEqualTo("YES/NO");
        assertThat(SheetLegacyCodes.DataType.normalize("DROPDOWN")).isEqualTo("LIST-1");
        assertThat(SheetLegacyCodes.DataType.normalize("Danh sách (chọn 1)")).isEqualTo("LIST-1");
        assertThat(SheetLegacyCodes.DataType.normalize("MULTISELECT")).isEqualTo("LIST-N");
        assertThat(SheetLegacyCodes.DataType.normalize("Danh sách (chọn nhiều)")).isEqualTo("LIST-N");
        assertThat(SheetLegacyCodes.DataType.normalize("CHECKLIST")).isEqualTo("CHECKBOX");
        assertThat(SheetLegacyCodes.DataType.normalize("Checklistbox")).isEqualTo("CHECKBOX");
    }

    @Test
    void dataTypeKeepsNewCodesAndDefaultsBlankToText() {
        for (String code : new String[] {"SO", "CHUOI", "DATE", "YES/NO", "LIST-1", "LIST-N", "CHECKBOX"}) {
            assertThat(SheetLegacyCodes.DataType.normalize(code)).isEqualTo(code);
            assertThat(SheetLegacyCodes.DataType.normalize(code.toLowerCase())).isEqualTo(code);
        }
        assertThat(SheetLegacyCodes.DataType.normalize(null)).isEqualTo("CHUOI");
        assertThat(SheetLegacyCodes.DataType.normalize("  ")).isEqualTo("CHUOI");
        assertThat(SheetLegacyCodes.DataType.normalize("xyz")).isEqualTo("XYZ");
    }

    @Test
    void dataTypeVariantsCoverNewAndOldSpellingsForFiltering() {
        assertThat(SheetLegacyCodes.DataType.variants("LIST-1")).contains("LIST-1", "DROPDOWN", "CHỌN 1");
        assertThat(SheetLegacyCodes.DataType.variants("NUMBER")).contains("SO", "NUMBER", "SỐ");
        assertThat(SheetLegacyCodes.DataType.variants("zzz")).containsExactly("ZZZ");
    }

    @Test
    void indicatorKeepsViSinhAndDieuKienBqUnmapped() {
        assertThat(SheetLegacyCodes.Indicator.ALIAS.normalize("CAM_QUAN")).isEqualTo("0");
        assertThat(SheetLegacyCodes.Indicator.ALIAS.normalize("KY_THUAT")).isEqualTo("1");
        assertThat(SheetLegacyCodes.Indicator.ALIAS.normalize("HOA_LY")).isEqualTo("2");
        assertThat(SheetLegacyCodes.Indicator.ALIAS.normalize("AN_TOAN")).isEqualTo("1");
        assertThat(SheetLegacyCodes.Indicator.ALIAS.normalize("VI_SINH")).isEqualTo("VI_SINH");
        assertThat(SheetLegacyCodes.Indicator.ALIAS.normalize("DIEU_KIEN_BQ")).isEqualTo("DIEU_KIEN_BQ");
    }

    @Test
    void storageCheckMapsPeriodsAndAdhoc() {
        assertThat(SheetLegacyCodes.StorageCheck.ALIAS.normalize("NGAY")).isEqualTo("0");
        assertThat(SheetLegacyCodes.StorageCheck.ALIAS.normalize("NAM")).isEqualTo("4");
        assertThat(SheetLegacyCodes.StorageCheck.ALIAS.is("dot_xuat", SheetLegacyCodes.StorageCheck.ADHOC)).isTrue();
    }

    @Test
    void catStatusOnlyHetHieuLucIsLocked() {
        assertThat(SheetLegacyCodes.CatStatus.isEditable(1)).isTrue();
        assertThat(SheetLegacyCodes.CatStatus.isEditable(3)).isTrue();
        assertThat(SheetLegacyCodes.CatStatus.isEditable(0)).isFalse();
        assertThat(SheetLegacyCodes.CatStatus.isEditable(null)).isFalse();
        assertThat(SheetLegacyCodes.CatStatus.label(1)).isEqualTo("Hiệu lực");
        assertThat(SheetLegacyCodes.CatStatus.label(3)).isEqualTo("Chưa hiệu lực");
        assertThat(SheetLegacyCodes.CatStatus.label(0)).isEqualTo("Hết hiệu lực");
        assertThat(SheetLegacyCodes.CatStatus.label(null)).isEqualTo("Hết hiệu lực");
    }
}
