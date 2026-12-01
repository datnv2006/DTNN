package com.fis.inventory.constants;

import com.business.common.service.support.LegacyCodeAlias;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Loại bảo hành / loại bảo dưỡng ({@code EQUIPMENT_MAINTENANCE.WARRANTY_TYPE}) theo sheet BA: TYPE WARRANTY (0..3) cho
 * tab Bảo hành, TYPE MAINTENANCE (0..4) cho tab Bảo dưỡng. Hai bảng mã cũ→mới KHÁC nhau (PERIODIC là 1 ở Bảo hành nhưng
 * 0 ở Bảo dưỡng) nên phải tách theo {@code SERVICE_TYPE}. Đọc cả mã cũ lẫn mới, ghi mã mới — xem {@link LegacyCodeAlias}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EquipmentServiceCodes {

    public static final String SERVICE_WARRANTY = "WARRANTY";
    public static final String SERVICE_MAINTENANCE = "MAINTENANCE";

    private static final LegacyCodeAlias WARRANTY = LegacyCodeAlias.of(
            "THEO_HD", "0", "PERIODIC", "1", "INCIDENT", "2", "REPAIR", "3",
            // Mã chữ của TYPE WARRANTY cũ trong AP_DOMAIN.
            "DINH_KY", "1", "SU_CO", "2", "SUA_CHUA", "3");
    private static final LegacyCodeAlias MAINTENANCE = LegacyCodeAlias.of(
            "PERIODIC", "0", "INCIDENT", "1", "REPAIR", "2", "THEO_HD", "3", "INCIDENT_WARRANTY", "4");

    /**
     * Mã MỚI của {@code code} ở loại dịch vụ {@code serviceType} (mã cũ PERIODIC… → 0..4). Không biết loại dịch vụ hoặc mã
     * rỗng thì trả nguyên giá trị để validate hiện có xử lý; mã không nhận ra cũng giữ nguyên.
     */
    public static String normalize(String serviceType, String code) {
        if (SERVICE_WARRANTY.equals(serviceType)) {
            return orSame(WARRANTY.normalize(code), code);
        }
        if (SERVICE_MAINTENANCE.equals(serviceType)) {
            return orSame(MAINTENANCE.normalize(code), code);
        }
        return code;
    }

    private static String orSame(String normalized, String original) {
        return normalized == null ? original : normalized;
    }

    /**
     * Mọi mã có thể đang nằm trong cột cho cùng nghĩa với {@code code} ở loại dịch vụ {@code serviceType}. Không biết loại
     * dịch vụ thì không đoán nghĩa của mã số: chỉ trả đúng giá trị nhập.
     */
    public static List<String> codesOf(String serviceType, String code) {
        if (SERVICE_WARRANTY.equals(serviceType)) {
            return WARRANTY.codesOf(code);
        }
        if (SERVICE_MAINTENANCE.equals(serviceType)) {
            return MAINTENANCE.codesOf(code);
        }
        return code == null || code.isBlank() ? List.of() : List.of(code.trim());
    }
}
