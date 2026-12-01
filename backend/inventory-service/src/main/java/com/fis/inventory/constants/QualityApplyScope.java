package com.fis.inventory.constants;

import com.business.common.service.support.LegacyCodeAlias;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Điều kiện áp dụng của bộ chỉ tiêu ({@code QUALITY_CRITERIA_SET.APPLY_SCOPE}) — AP_DOMAIN {@code APPLY_COND} của sheet
 * BA "Danh mục dùng chung": 0 = Nhập hàng, 1 = Xuất hàng. Dữ liệu cũ lưu {@code NhapHang}/{@code XuatHang} (TYPE
 * {@code DKAPDUNG}); quy tắc đọc cũ + mới, ghi mới xem {@link LegacyCodeAlias}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class QualityApplyScope {

    public static final String IMPORT = "0";
    public static final String EXPORT = "1";
    /** Mã cũ (TYPE DKAPDUNG) — chỉ để đọc. */
    public static final String LEGACY_IMPORT = "NhapHang";
    public static final String LEGACY_EXPORT = "XuatHang";

    private static final LegacyCodeAlias ALIAS = LegacyCodeAlias.of(LEGACY_IMPORT, IMPORT, LEGACY_EXPORT, EXPORT);

    /** Quy mã (mới hoặc cũ) về mã mới; mã lạ giữ nguyên, rỗng thì {@code null}. */
    public static String normalize(String code) {
        return ALIAS.normalize(code);
    }

    /** Mọi mã đang có thể nằm trong cột cho cùng một điều kiện (mã mới + mã cũ) — dùng cho lọc/tra bản đang có. */
    public static List<String> codesOf(String code) {
        return ALIAS.codesOf(code);
    }
}
