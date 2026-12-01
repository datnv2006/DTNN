package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Mốc ngày của các màn Bộ/Ngành — tính theo giờ Việt Nam, không theo múi giờ máy chủ. */
final class MinistryDates {

    private MinistryDates() {
    }

    static LocalDate today() {
        return LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
    }

    /** Khóa Sửa/Xóa: ngày nhập bản ghi lần đầu (CREATED_AT) cũ hơn hôm nay − M ngày. */
    static boolean isLocked(LocalDateTime createdAt, int lockDays) {
        return createdAt != null && createdAt.toLocalDate().isBefore(today().minusDays(lockDays));
    }
}
