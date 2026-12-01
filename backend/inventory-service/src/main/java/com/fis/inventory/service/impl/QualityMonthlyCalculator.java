package com.fis.inventory.service.impl;

import com.fis.inventory.model.QualityMonthlyTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Phần THUẦN (không DB, không Spring) của màn "Import báo cáo chất lượng theo tháng": đọc số / ngày người dùng nhập, tính
 * Tổng / An toàn / Không an toàn, đổi đơn vị lượng xuất ra tấn. Tách riêng để kiểm thử từng luật của md mà không dựng
 * service.
 */
final class QualityMonthlyCalculator {

    /** Ngày hiển thị / ghi vào file: dd/MM/yyyy. */
    static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    /** "1,040" — dấu phẩy ngăn nhóm nghìn (đúng 3 chữ số sau mỗi dấu phẩy). */
    private static final Pattern COMMA_THOUSANDS = Pattern.compile("\\d{1,3}(,\\d{3})+");
    /** Ngày chữ: d/M/yyyy, cũng nhận dấu - hoặc . làm dấu ngăn. */
    private static final Pattern DMY = Pattern.compile("^(\\d{1,2})[/\\-.](\\d{1,2})[/\\-.](\\d{4})$");
    private static final DateTimeFormatter DMY_STRICT = DateTimeFormatter.ofPattern("d/M/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter ISO_STRICT = DateTimeFormatter.ofPattern("uuuu-M-d")
            .withResolverStyle(ResolverStyle.STRICT);
    /** Mốc "ngày 0" của số seri ngày Excel (hệ 1900, đã bù lỗi năm nhuận 1900). */
    private static final LocalDate EXCEL_EPOCH = LocalDate.of(1899, 12, 30);
    /** Chặn chuỗi số dài bất thường trước khi lưu vào cột VALUE VARCHAR2(300). */
    private static final int MAX_NUMBER_TEXT = 40;

    /**
     * Luật đơn vị khối lượng theo MÃ {@code AP_DOMAIN TYPE='UNIT'} (không phải mã chứng từ): 4 g, 5 kg, 11 Tấn, 12 Tạ,
     * 13 Yến. Giá trị = số TẤN của 1 đơn vị.
     */
    static final String UNIT_GRAM = "4";
    static final String UNIT_KILOGRAM = "5";
    static final String UNIT_TON = "11";
    static final String UNIT_QUINTAL = "12";
    static final String UNIT_YEN = "13";

    private QualityMonthlyCalculator() {
    }

    // ------------------------------------------------------------------------------------------------------ số

    /**
     * Số người dùng nhập (md dòng 98: nhận ô số Excel, "1,999.47", "1,040", "13,9"; "-" / trống = không có giá trị).
     *
     * @return số, hoặc {@code null} khi trống / "-"
     * @throws NumberFormatException khi không đọc được thành số
     */
    static BigDecimal parseNumber(String text) {
        String s = text == null ? "" : text.trim();
        if (s.isEmpty() || "-".equals(s)) {
            return null;
        }
        if (s.indexOf('.') >= 0) {
            s = s.replace(",", "");
        } else if (COMMA_THOUSANDS.matcher(s).matches()) {
            s = s.replace(",", "");
        } else {
            s = s.replaceAll(",+", ".");
        }
        BigDecimal value = new BigDecimal(s);
        if (value.stripTrailingZeros().toPlainString().length() > MAX_NUMBER_TEXT) {
            throw new NumberFormatException("Số quá dài");
        }
        return value;
    }

    /** Chuỗi lưu vào cột VALUE: dấu chấm thập phân, không số 0 thừa, không ký hiệu khoa học. */
    static String canonical(BigDecimal value) {
        if (value == null) {
            return null;
        }
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.signum() == 0 ? "0" : stripped.toPlainString();
    }

    /** Số trong {@code values} (trống ⇒ 0) — dùng cho Tổng và điều kiện côn trùng sống. */
    static BigDecimal numberOrZero(Map<String, String> values, String columnCode) {
        String raw = values == null ? null : values.get(columnCode);
        if (raw == null || raw.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            BigDecimal parsed = parseNumber(raw);
            return parsed == null ? BigDecimal.ZERO : parsed;
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    // ------------------------------------------------------------------------------------------------------ ngày

    /**
     * Ngày người dùng nhập (md dòng 100: ô ngày Excel, dd/mm/yyyy, yyyy-mm-dd).
     *
     * @return ngày, hoặc {@code null} khi trống
     * @throws IllegalArgumentException khi sai định dạng
     */
    static LocalDate parseDate(String text) {
        String s = text == null ? "" : text.trim();
        if (s.isEmpty()) {
            return null;
        }
        Matcher dmy = DMY.matcher(s);
        try {
            if (dmy.matches()) {
                return LocalDate.parse(dmy.group(1) + "/" + dmy.group(2) + "/" + dmy.group(3), DMY_STRICT);
            }
            return LocalDate.parse(s, ISO_STRICT);
        } catch (java.time.DateTimeException e) {
            throw new IllegalArgumentException("Ngày sai định dạng: " + s, e);
        }
    }

    /** Số seri ngày Excel → ngày (phần giờ bỏ). */
    static LocalDate fromExcelSerial(double serial) {
        if (Double.isNaN(serial) || serial < 1 || serial > 2_958_465) {
            throw new IllegalArgumentException("Số seri ngày không hợp lệ: " + serial);
        }
        return EXCEL_EPOCH.plusDays((long) Math.floor(serial));
    }

    static String formatDate(LocalDate date) {
        return date == null ? "" : date.format(DISPLAY_DATE);
    }

    // ------------------------------------------------------------------------------------------------------ tính

    /** Tổng = cộng các cột lượng của mẫu (cột trống tính 0). */
    static BigDecimal total(QualityMonthlyTemplate template, Map<String, String> values) {
        BigDecimal sum = BigDecimal.ZERO;
        for (String columnCode : template.quantityCodes()) {
            sum = sum.add(numberOrZero(values, columnCode));
        }
        return sum;
    }

    /**
     * An toàn khi MỌI mã cảm quan của mẫu = 0 và (nếu mẫu có) Côn trùng sống = 0 (trống tính 0) — Gạo/Thóc 3 điều kiện,
     * Muối 3 mã. Chỉ cần một điều kiện không đạt là Không an toàn.
     */
    static boolean isSafe(QualityMonthlyTemplate template, Map<String, String> values) {
        for (String columnCode : template.safetyCodes()) {
            String code = values == null ? null : values.get(columnCode);
            if (code == null || !"0".equals(code.trim())) {
                return false;
            }
        }
        if (template.liveInsectCode() != null) {
            return numberOrZero(values, template.liveInsectCode()).signum() == 0;
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------------------ đơn vị

    /**
     * Số lượng theo đơn vị tính của hàng → TẤN, theo MÃ UNIT: g (4) ÷ 1.000.000, kg (5) ÷ 1000, tạ (12) ÷ 10,
     * yến (13) ÷ 100; tấn (11) và mã lạ giữ nguyên (md: cột Lượng xuất tính bằng tấn).
     */
    static BigDecimal toTons(BigDecimal qty, String unitCode) {
        if (qty == null) {
            return BigDecimal.ZERO;
        }
        String key = QualityMonthlyTemplate.normalize(unitCode);
        return switch (key) {
            case UNIT_GRAM -> qty.movePointLeft(6);
            case UNIT_KILOGRAM -> qty.movePointLeft(3);
            case UNIT_QUINTAL -> qty.movePointLeft(1);
            case UNIT_YEN -> qty.movePointLeft(2);
            default -> qty; // UNIT_TON và mã không nhận ra
        };
    }

    /** "dd/MM/yyyy, dd/MM/yyyy" theo thứ tự tăng dần, bỏ ngày trùng. */
    static String joinDates(List<LocalDate> dates) {
        return dates.stream().distinct().sorted().map(QualityMonthlyCalculator::formatDate)
                .collect(java.util.stream.Collectors.joining(", "));
    }
}
