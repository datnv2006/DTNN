package com.fis.inventory.model;

import java.time.LocalDate;

/**
 * Trạng thái bảo hành 4 mức (EQUIPMENT_MAINTENANCE.WARRANTY_STATE) — theo database-design.md B9a
 * (đổi 2026-08-06, tab Tra cứu thông tin BH).
 *
 * <p>Đây là giá trị DẪN XUẤT theo ngày xem: cột trong DB chỉ là ảnh chụp lúc ghi để index/báo cáo,
 * nên mọi chỗ hiển thị và lọc phải tính lại từ ngày bắt đầu/hết hạn so với hôm nay.</p>
 */
public final class WarrantyState {

    /** Chưa đến hạn bảo hành — ngày bắt đầu sau hôm nay. */
    public static final String NOT_STARTED = "NOT_STARTED";
    /** Đang bảo hành — trong hạn, còn hơn {@link #NEAR_EXPIRY_DAYS} ngày. */
    public static final String ACTIVE = "ACTIVE";
    /** Sắp hết hạn — còn 0..{@link #NEAR_EXPIRY_DAYS} ngày. */
    public static final String NEAR_EXPIRY = "NEAR_EXPIRY";
    /** Quá hạn — ngày hết hạn trước hôm nay. */
    public static final String EXPIRED = "EXPIRED";

    public static final int NEAR_EXPIRY_DAYS = 60;

    private WarrantyState() {
    }

    /** @return {@code null} khi chưa đủ ngày để kết luận (chưa có ngày hết hạn). */
    public static String derive(LocalDate startDate, LocalDate endDate, LocalDate today) {
        if (startDate != null && startDate.isAfter(today)) {
            return NOT_STARTED;
        }
        if (endDate == null) {
            return null;
        }
        if (endDate.isBefore(today)) {
            return EXPIRED;
        }
        return endDate.isAfter(today.plusDays(NEAR_EXPIRY_DAYS)) ? ACTIVE : NEAR_EXPIRY;
    }
}
