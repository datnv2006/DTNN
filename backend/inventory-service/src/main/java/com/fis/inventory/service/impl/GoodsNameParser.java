package com.fis.inventory.service.impl;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Tách Tên hàng hóa thành 5 mảnh để điền các ô chỉ đọc của biểu mẫu (đặc tả mục 2).
 *
 * <p>Dạng tên hàng của hệ thống:
 * {@code "Gạo hạt ngắn - tỷ lệ tấm 5% - Đông - Xuân - 2025 - xuất xứ trong nước"} →
 * Tên hàng {@code Gạo hạt ngắn} · Tỷ lệ tấm {@code 5%} · Mùa vụ {@code Đông - Xuân} ·
 * Năm nhập {@code 2025} · Xuất xứ {@code trong nước}.</p>
 *
 * <p><b>Nhận DẠNG từng mảnh, không cắt theo vị trí.</b> Tên muối và vật tư không có tỷ lệ tấm lẫn
 * mùa vụ; cắt theo vị trí thì Năm nhập rơi vào ô Tỷ lệ tấm. Mảnh nào không khớp dạng nào thì gom
 * lại làm Mùa vụ — mùa vụ hay được viết thành "Đông - Xuân", tức 2 mảnh.</p>
 *
 * <p>Là bản Java của {@code features/quality/shared/utils/goods-name.util.ts} phía Angular. Hai bản
 * phải cho cùng kết quả: FE tách để HIỂN THỊ ngay khi chọn hợp đồng, BE tách lại để LƯU — không tin
 * giá trị client gửi. Sửa quy tắc ở một bên thì phải sửa bên kia.</p>
 *
 * <p>Kết quả chỉ dùng lúc lập biên bản; lưu xong thì nằm cứng trong {@code DOC_GOODS}, đổi quy tắc
 * sau này không làm lệch biên bản cũ.</p>
 */
@Component
public class GoodsNameParser {

    private static final Pattern YEAR = Pattern.compile("^(19|20)\\d{2}$");
    private static final String ORIGIN_PREFIX = "xuất xứ";

    /** 5 mảnh tách được; trường nào không nhận dạng được thì {@code null}. */
    public record Parts(String shortName, String brokenRate, String cropSeason,
                        Integer importYear, String origin) {

        public static Parts empty() {
            return new Parts(null, null, null, null, null);
        }
    }

    public Parts split(String goodsName) {
        String raw = goodsName == null ? "" : goodsName.trim();
        if (raw.isEmpty()) {
            return Parts.empty();
        }
        List<String> parts = Arrays.stream(raw.split("-"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        if (parts.isEmpty()) {
            return Parts.empty();
        }

        String brokenRate = null;
        String origin = null;
        Integer importYear = null;
        List<String> leftovers = new ArrayList<>();

        for (String part : parts.subList(1, parts.size())) {
            String lower = part.toLowerCase(Locale.ROOT);
            if (lower.contains("tấm")) {
                brokenRate = brokenRateOf(part);
            } else if (lower.startsWith(ORIGIN_PREFIX)) {
                String value = part.substring(ORIGIN_PREFIX.length()).trim();
                origin = value.isEmpty() ? part : value;
            } else if (YEAR.matcher(part).matches()) {
                importYear = Integer.valueOf(part);
            } else {
                leftovers.add(part);
            }
        }

        String cropSeason = leftovers.isEmpty() ? null : String.join(" - ", leftovers);
        return new Parts(parts.get(0), brokenRate, cropSeason, importYear, origin);
    }

    /** "tỷ lệ tấm 5%" → "5%"; quét tuyến tính và bỏ khoảng trắng giữa số với %. */
    private String brokenRateOf(String part) {
        int cursor = 0;
        while (cursor < part.length()) {
            if (!isAsciiDigit(part.charAt(cursor))) {
                cursor++;
                continue;
            }
            int start = cursor;
            while (cursor < part.length() && isAsciiDigit(part.charAt(cursor))) cursor++;
            int end = cursor;
            while (cursor < part.length() && isRateSpace(part.charAt(cursor))) cursor++;
            if (cursor < part.length() && part.charAt(cursor) == '%') {
                return part.substring(start, end) + "%";
            }
        }
        return part;
    }

    private static boolean isAsciiDigit(char value) { return value >= '0' && value <= '9'; }

    // Giữ cùng tập khoảng trắng với regex Java mặc định: dấu cách và các ký tự từ tab đến carriage return.
    private static boolean isRateSpace(char value) { return value == ' ' || (value >= '\t' && value <= '\r'); }
}
