package com.fis.inventory.constants;

import com.business.common.service.support.LegacyCodeAlias;
import com.business.common.service.support.SheetLegacyCodes;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Mã của sổ/nhật ký bảo quản theo sheet BA "Danh mục dùng chung" kèm bảng quy mã cũ (đọc cũ + mới, ghi mới — xem
 * {@link LegacyCodeAlias}).
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PreservationCodes {

    /** STORAGE_CHECK — Loại kiểm tra của lần ghi chép: 0 Hàng ngày · 1 tuần · 2 tháng · 3 quý · 4 năm · 5 Đột xuất. */
    public static final class CheckType {
        public static final String ADHOC = SheetLegacyCodes.StorageCheck.ADHOC;
        public static final LegacyCodeAlias ALIAS = SheetLegacyCodes.StorageCheck.ALIAS;

        private CheckType() { }
    }

    /** LOG_STATUS — Trạng thái sổ: 0 Đã đóng · 1 Đang mở · 2 Chưa mở (mã cũ da-dong/da-mo/chua-mo). */
    public static final class LogStatus {
        public static final String CLOSED = "0";
        public static final String OPEN = "1";
        public static final String NOT_OPEN = "2";
        public static final LegacyCodeAlias ALIAS = LegacyCodeAlias.of(
                "da-dong", CLOSED, "da-mo", OPEN, "chua-mo", NOT_OPEN);

        private LogStatus() { }
    }

    /** PRO_RANGE — Phạm vi xử lý sự cố: 0 Trong thẩm quyền · 1 Vượt thẩm quyền (mã cũ IN_AUTHORITY/OUT_AUTHORITY). */
    public static final class IncidentScope {
        public static final String IN_AUTHORITY = "0";
        public static final String OUT_AUTHORITY = "1";
        public static final LegacyCodeAlias ALIAS = LegacyCodeAlias.of(
                "IN_AUTHORITY", IN_AUTHORITY, "OUT_AUTHORITY", OUT_AUTHORITY);

        private IncidentScope() { }
    }
}
