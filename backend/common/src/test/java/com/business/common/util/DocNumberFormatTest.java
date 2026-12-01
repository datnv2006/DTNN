package com.business.common.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Dựng số từ {@code DOC_TYPE.NUMBERING_RULE} — các dạng nguyên tắc thật đang có trên DEV 06/10. */
class DocNumberFormatTest {

    private static final Map<String, String> FULL = Map.of(
            "MaChungTu", "STD", "So", "0001", "Nam", "2026", "ChiCuc", "CCKVI", "Phong", "QLHDT");

    @Test
    @DisplayName("Mẫu dấu - và / của 76 loại chứng từ: thay đủ 5 thành phần")
    void formatsCommonRules() {
        assertThat(DocNumberFormat.format("{MaChungTu}-{So}-{Nam}-{ChiCuc}-{Phong}", FULL))
                .isEqualTo("STD-0001-2026-CCKVI-QLHDT");
        assertThat(DocNumberFormat.format("{MaChungTu}/{So}/{Nam}/{ChiCuc}/{Phong}", FULL))
                .isEqualTo("STD/0001/2026/CCKVI/QLHDT");
    }

    @Test
    @DisplayName("Thành phần không có giá trị (Phòng của user cấp Chi cục, {Ma} gõ sai) bỏ cùng dấu phân cách đứng trước")
    void dropsMissingTokens() {
        Map<String, String> noPhong = Map.of("MaChungTu", "STD", "So", "0001", "Nam", "2026", "ChiCuc", "CCKVI");
        assertThat(DocNumberFormat.format("{MaChungTu}-{So}-{Nam}-{ChiCuc}-{Phong}", noPhong))
                .isEqualTo("STD-0001-2026-CCKVI");
        assertThat(DocNumberFormat.format("{Ma}/{So}/{Nam}", noPhong)).isEqualTo("0001/2026");
        assertThat(DocNumberFormat.format("{MaChungTu} {So}/{Nam}/{ChiCuc}-{Phong}", noPhong))
                .isEqualTo("STD 0001/2026/CCKVI");
    }

    @Test
    @DisplayName("Nguyên tắc dạng mảng JSON của màn Danh mục chứng từ ghép bằng /")
    void formatsJsonArrayRules() {
        assertThat(DocNumberFormat.normalizeRule("[\"So\",\"MaChungTu\",\"Nam\"]")).isEqualTo("{So}/{MaChungTu}/{Nam}");
        assertThat(DocNumberFormat.format("[\"So\",\"MaChungTu\",\"Nam\"]", FULL)).isEqualTo("0001/STD/2026");
    }

    @Test
    @DisplayName("Mã thành phần kiểu CHI_CUC / ChiCuc (AP_DOMAIN có cả 2) đều khớp; nguyên tắc trống dùng mẫu dự phòng")
    void matchesBothTokenStylesAndFallback() {
        assertThat(DocNumberFormat.format("{MA_CHUNG_TU}-{SO}-{CHI_CUC}", FULL)).isEqualTo("STD-0001-CCKVI");
        assertThat(DocNumberFormat.format("  ", FULL)).isEqualTo("STD/0001/2026/CCKVI");
        assertThat(DocNumberFormat.format(null, FULL)).isEqualTo("STD/0001/2026/CCKVI");
    }

    @Test
    @DisplayName("Giá trị có ký tự đặc biệt của regex ($, \\) vẫn chèn nguyên văn")
    void quotesReplacement() {
        assertThat(DocNumberFormat.format("{MaChungTu}-{So}", Map.of("MaChungTu", "A$1\\B", "So", "0001")))
                .isEqualTo("A$1\\B-0001");
    }

    @Test
    @DisplayName("usesToken: nhận {ChiCuc} ở cả mẫu chuỗi, kiểu CHI_CUC và mảng JSON")
    void detectsTokens() {
        assertThat(DocNumberFormat.usesToken("{MaChungTu}-{So}-{Nam}-{ChiCuc}-{Phong}", "ChiCuc")).isTrue();
        assertThat(DocNumberFormat.usesToken("{MA_CHUNG_TU}/{CHI_CUC}", "ChiCuc")).isTrue();
        assertThat(DocNumberFormat.usesToken("[\"ChiCuc\",\"So\"]", "ChiCuc")).isTrue();
        assertThat(DocNumberFormat.usesToken("{Ma}/{So}/{Nam}", "ChiCuc")).isFalse();
    }
}
