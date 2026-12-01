package com.fis.inventory.service.impl;

import com.fis.inventory.model.QualityMonthlyTemplate;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Luật số / ngày / tính toán của màn Import báo cáo chất lượng theo tháng (md "Quy tắc đọc và kiểm tra"). */
class QualityMonthlyCalculatorTest {

    private static void assertNumber(String expected, String input) {
        BigDecimal actual = QualityMonthlyCalculator.parseNumber(input);
        assertTrue(new BigDecimal(expected).compareTo(actual) == 0, input + " → " + actual + ", cần " + expected);
    }

    @Test
    void parseNumber_nhanCacDangMdNeu() {
        assertNumber("140", "140");
        assertNumber("1999.47", "1,999.47");
        assertNumber("1040", "1,040");
        assertNumber("13.9", "13,9");
        assertNumber("1999999", "1,999,999");
        assertNumber("0.5", "0,5");
        assertNumber("-2.5", "-2.5");
    }

    @Test
    void parseNumber_trongHoacGachNgangLaKhongCoGiaTri() {
        assertNull(QualityMonthlyCalculator.parseNumber(null));
        assertNull(QualityMonthlyCalculator.parseNumber(""));
        assertNull(QualityMonthlyCalculator.parseNumber("   "));
        assertNull(QualityMonthlyCalculator.parseNumber("-"));
    }

    @Test
    void parseNumber_khongPhaiSoThiNem() {
        assertThrows(NumberFormatException.class, () -> QualityMonthlyCalculator.parseNumber("abc"));
        assertThrows(NumberFormatException.class, () -> QualityMonthlyCalculator.parseNumber("12a"));
        assertThrows(NumberFormatException.class, () -> QualityMonthlyCalculator.parseNumber("1,2,3"));
        assertThrows(NumberFormatException.class, () -> QualityMonthlyCalculator.parseNumber("1".repeat(60)));
    }

    @Test
    void canonical_boSoKhongThuaVaKyHieuKhoaHoc() {
        assertEquals("140.5", QualityMonthlyCalculator.canonical(new BigDecimal("140.50")));
        assertEquals("100", QualityMonthlyCalculator.canonical(new BigDecimal("100")));
        assertEquals("100", QualityMonthlyCalculator.canonical(new BigDecimal("1E+2")));
        assertEquals("0", QualityMonthlyCalculator.canonical(new BigDecimal("0.00")));
        assertNull(QualityMonthlyCalculator.canonical(null));
    }

    @Test
    void parseDate_nhanDdMmYyyyVaYyyyMmDd() {
        LocalDate expected = LocalDate.of(2026, 10, 5);
        assertEquals(expected, QualityMonthlyCalculator.parseDate("05/10/2026"));
        assertEquals(expected, QualityMonthlyCalculator.parseDate("5/10/2026"));
        assertEquals(expected, QualityMonthlyCalculator.parseDate("05-10-2026"));
        assertEquals(expected, QualityMonthlyCalculator.parseDate("05.10.2026"));
        assertEquals(expected, QualityMonthlyCalculator.parseDate("2026-10-05"));
        assertNull(QualityMonthlyCalculator.parseDate(""));
        assertNull(QualityMonthlyCalculator.parseDate(null));
    }

    @Test
    void parseDate_ngayKhongCoThatThiNem() {
        assertThrows(IllegalArgumentException.class, () -> QualityMonthlyCalculator.parseDate("31/02/2026"));
        assertThrows(IllegalArgumentException.class, () -> QualityMonthlyCalculator.parseDate("2026-13-01"));
        assertThrows(IllegalArgumentException.class, () -> QualityMonthlyCalculator.parseDate("05/10/26"));
        assertThrows(IllegalArgumentException.class, () -> QualityMonthlyCalculator.parseDate("abc"));
    }

    @Test
    void fromExcelSerial_moc1899_12_30() {
        assertEquals(LocalDate.of(2023, 3, 15), QualityMonthlyCalculator.fromExcelSerial(45000));
        // Phần giờ bị bỏ.
        assertEquals(LocalDate.of(2023, 3, 15), QualityMonthlyCalculator.fromExcelSerial(45000.75));
        assertThrows(IllegalArgumentException.class, () -> QualityMonthlyCalculator.fromExcelSerial(0));
        assertThrows(IllegalArgumentException.class, () -> QualityMonthlyCalculator.fromExcelSerial(Double.NaN));
    }

    @Test
    void formatDate_ddMmYyyy() {
        assertEquals("05/10/2026", QualityMonthlyCalculator.formatDate(LocalDate.of(2026, 10, 5)));
        assertEquals("", QualityMonthlyCalculator.formatDate(null));
    }

    // -------------------------------------------------------------------------------------------- Tổng / An toàn

    @Test
    void total_congCacCotLuongCuaMau_cotTrongTinh0() {
        assertTrue(new BigDecimal("200").compareTo(QualityMonthlyCalculator.total(QualityMonthlyTemplate.GAO,
                Map.of("QTY_N2", "140", "QTY_AST", "60"))) == 0);
        assertTrue(new BigDecimal("140").compareTo(QualityMonthlyCalculator.total(QualityMonthlyTemplate.GAO,
                Map.of("QTY_N2", "140"))) == 0);
        // Thóc: 4 cột lượng (Đổ rời / Đóng bao × BQ AST / BQ N2).
        assertTrue(new BigDecimal("100.5").compareTo(QualityMonthlyCalculator.total(QualityMonthlyTemplate.THOC,
                Map.of("QTY_AST_BULK", "10", "QTY_AST_BAG", "20.5", "QTY_N2_BULK", "30", "QTY_N2_BAG", "40"))) == 0);
        assertTrue(new BigDecimal("648.782").compareTo(QualityMonthlyCalculator.total(QualityMonthlyTemplate.MUOI,
                Map.of("QTY", "648.782"))) == 0);
        // Cột "Áp suất âm" không phải cột lượng nên không vào Tổng.
        assertTrue(new BigDecimal("10").compareTo(QualityMonthlyCalculator.total(QualityMonthlyTemplate.GAO,
                Map.of("QTY_N2", "10", "MOISTURE", "13.9", "NEG_PRESSURE", "-200"))) == 0);
    }

    @Test
    void isSafe_gao_canMaCamQuanBang0VaConTrungSongBang0() {
        Map<String, String> ok = Map.of("COLOR_TASTE_CODE", "0", "MOLD_CODE", "0", "LIVE_INSECT", "0");
        assertTrue(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.GAO, ok));
        // Côn trùng sống trống tính 0 (md).
        assertTrue(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.GAO,
                Map.of("COLOR_TASTE_CODE", "0", "MOLD_CODE", "0")));
        assertFalse(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.GAO,
                Map.of("COLOR_TASTE_CODE", "0", "MOLD_CODE", "0", "LIVE_INSECT", "2")));
        assertFalse(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.GAO,
                Map.of("COLOR_TASTE_CODE", "1", "MOLD_CODE", "0", "LIVE_INSECT", "0")));
        assertFalse(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.GAO,
                Map.of("COLOR_TASTE_CODE", "0", "MOLD_CODE", "1")));
        // Thiếu mã cảm quan: không chứng minh được an toàn.
        assertFalse(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.GAO, Map.of("COLOR_TASTE_CODE", "0")));
    }

    @Test
    void isSafe_thoc_giongGao() {
        assertTrue(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.THOC,
                Map.of("COLOR_TASTE_CODE", "0", "MOLD_CODE", "0", "LIVE_INSECT", "0")));
        assertFalse(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.THOC,
                Map.of("COLOR_TASTE_CODE", "0", "MOLD_CODE", "0", "LIVE_INSECT", "1")));
    }

    @Test
    void isSafe_muoi_ba_maCamQuan_khongCoConTrung() {
        assertTrue(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.MUOI,
                Map.of("COLOR_CODE", "0", "TASTE_CODE", "0", "APPEARANCE_CODE", "0")));
        assertFalse(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.MUOI,
                Map.of("COLOR_CODE", "0", "TASTE_CODE", "0", "APPEARANCE_CODE", "1")));
        assertFalse(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.MUOI,
                Map.of("COLOR_CODE", "0", "TASTE_CODE", "0")));
    }

    @Test
    void ketLuan_khongAnhHuongAnToan() {
        // Kết luận là cột ghi nhận người dùng nhập, không phải điều kiện tự tính An toàn.
        assertTrue(QualityMonthlyCalculator.isSafe(QualityMonthlyTemplate.MUOI,
                Map.of("COLOR_CODE", "0", "TASTE_CODE", "0", "APPEARANCE_CODE", "0", "CONCLUSION_CODE", "1")));
    }

    // -------------------------------------------------------------------------------------------- đơn vị

    @Test
    void toTons_doiGKgTaYenRaTanTheoMaUnit_donViLaGiuNguyen() {
        // Mã AP_DOMAIN TYPE='UNIT': 4 g, 5 kg, 11 Tấn, 12 Tạ, 13 Yến, 0 Bao
        assertEquals(0, new BigDecimal("1").compareTo(QualityMonthlyCalculator.toTons(new BigDecimal("1000"), "5")));
        assertEquals(0, new BigDecimal("1.5").compareTo(QualityMonthlyCalculator.toTons(new BigDecimal("1500"), " 5 ")));
        assertEquals(0, new BigDecimal("1").compareTo(QualityMonthlyCalculator.toTons(new BigDecimal("1000000"), "4")));
        assertEquals(0, new BigDecimal("1").compareTo(QualityMonthlyCalculator.toTons(new BigDecimal("10"), "12")));
        assertEquals(0, new BigDecimal("1").compareTo(QualityMonthlyCalculator.toTons(new BigDecimal("100"), "13")));
        assertEquals(0, new BigDecimal("5").compareTo(QualityMonthlyCalculator.toTons(new BigDecimal("5"), "11")));
        assertTrue(new BigDecimal("5").compareTo(QualityMonthlyCalculator.toTons(new BigDecimal("5"), null)) == 0);
        assertEquals(0, new BigDecimal("5").compareTo(QualityMonthlyCalculator.toTons(new BigDecimal("5"), "0")));
        // Không so chữ: "kg" không còn là mã đơn vị.
        assertEquals(0, new BigDecimal("1000").compareTo(QualityMonthlyCalculator.toTons(new BigDecimal("1000"), "kg")));
        assertEquals(0, BigDecimal.ZERO.compareTo(QualityMonthlyCalculator.toTons(null, "5")));
    }

    @Test
    void joinDates_tangDanBoNgayTrung() {
        assertEquals("01/10/2026, 15/10/2026", QualityMonthlyCalculator.joinDates(List.of(
                LocalDate.of(2026, 10, 15), LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 15))));
        assertEquals("", QualityMonthlyCalculator.joinDates(List.of()));
    }
}
