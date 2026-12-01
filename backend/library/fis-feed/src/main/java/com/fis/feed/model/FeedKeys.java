package com.fis.feed.model;

import java.util.Locale;

/**
 * Không gian {@code khoa_nguon} tách theo loại nguồn (N1) để hai cấu hình cùng {@code bang} nhưng khác loại KHÔNG bao giờ
 * trùng khoá ở Kho (dòng 86 trộn REPORT + DOC):
 * <ul>
 *   <li>DOC = {@code DOC_HEADER_ID} (giữ nguyên);</li>
 *   <li>REPORT = {@code R<REPORT_INSTANCE_ID>};</li>
 *   <li>TABLE = {@code <TÊN_BẢNG>:<khoá chính>}.</li>
 * </ul>
 * Khoá thô (id) vẫn dùng nội bộ để đọc nguồn; chỉ envelope {@code khoa_nguon} và Kafka key dùng khoá đã tách.
 */
public final class FeedKeys {

    private FeedKeys() {
    }

    /**
     * Ngược của {@link #sourceKey}: nhận cả khoá thô lẫn dạng {@code khoa_nguon} (người dùng chép từ bản tin vào ô
     * "Khoá bản ghi nguồn" của màn xem trước). Không khớp tiền tố thì trả nguyên.
     */
    public static String rawKey(FeedDefinition def, String key) {
        if (key == null) {
            return null;
        }
        String k = key.trim();
        String prefix = switch (def.sourceKind()) {
            case FeedKind.REPORT -> "R";
            case FeedKind.TABLE -> def.sourceRef().toUpperCase(Locale.ROOT) + ":";
            default -> "";
        };
        return !prefix.isEmpty() && k.regionMatches(true, 0, prefix, 0, prefix.length()) ? k.substring(prefix.length()) : k;
    }

    public static String sourceKey(FeedDefinition def, String rawKey) {
        return switch (def.sourceKind()) {
            case FeedKind.REPORT -> "R" + rawKey;
            case FeedKind.TABLE -> def.sourceRef().toUpperCase(Locale.ROOT) + ":" + rawKey;
            default -> rawKey;
        };
    }
}
