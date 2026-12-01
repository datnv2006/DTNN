package com.fis.category.constants;

import com.business.common.service.support.LegacyCodeAlias;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Mục đích của loại hàng — AP_DOMAIN {@code PURPOSE} theo sheet BA: 0 Bảo quản · 1 Dự trữ · 2 Khác. Mã cũ
 * BAO_QUAN/DU_TRU/KHAC còn nằm trong dữ liệu và trong danh mục tới khi chuyển mã ⇒ ĐỌC nhận cả hai
 * ({@link LegacyCodeAlias}), GHI theo dòng đang hiệu lực của AP_DOMAIN.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PurposeCodes {

    public static final String OTHER = "2";
    public static final LegacyCodeAlias ALIAS = LegacyCodeAlias.of("BAO_QUAN", "0", "DU_TRU", "1", "KHAC", OTHER);
}
