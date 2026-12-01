package com.business.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Hằng số dùng chung cho module {@code common}.
 *
 * <p>Chỉ chứa thứ thật sự dùng chung giữa nhiều service. Hằng số riêng của một service thì để ở
 * {@code AppConstants} của service đó.</p>
 *
 * @since 11/08/2026
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AppConstants {

    /** Cột {@code STATUS} kiểu Integer, quy ước 1 = đang dùng / 0 = ngừng (xem CLAUDE.md §6). */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Status {
        public static final String ACTIVE = "1";
        public static final String INACTIVE = "0";
    }

    /** Tên bảng đồng bộ tương ứng với {@link SyncType}. */
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class SyncTable {
        /** Bảng khu vực đồng bộ. */
        public static final String SYNC_AREA = "SYNC_AREA";
        /** Bảng hợp đồng đồng bộ. */
        public static final String SYNC_CONTRACT = "SYNC_CONTRACT";
        /** Bảng chỉ tiêu hợp đồng đồng bộ. */
        public static final String SYNC_CONTRACT_CRITERIA = "SYNC_CONTRACT_CRITERIA";
        /** Bảng hàng hóa hợp đồng đồng bộ. */
        public static final String SYNC_CONTRACT_GOODS = "SYNC_CONTRACT_GOODS";
        /** Bảng quyết định đồng bộ. */
        public static final String SYNC_DECISION = "SYNC_DECISION";
        /** Bảng chi tiết quyết định đồng bộ. */
        public static final String SYNC_DECISION_DETAIL = "SYNC_DECISION_DETAIL";
        /** Bảng đơn vị/tổ chức đồng bộ. */
        public static final String SYNC_ORG_UNIT = "SYNC_ORG_UNIT";
        /** Bảng chức vụ đồng bộ. */
        public static final String SYNC_POSITION = "SYNC_POSITION";
        /** Bảng nhà cung cấp đồng bộ. */
        public static final String SYNC_SUPPLIER = "SYNC_SUPPLIER";
        /** Bảng người dùng đồng bộ. */
        public static final String SYNC_USER = "SYNC_USER";
    }
}
