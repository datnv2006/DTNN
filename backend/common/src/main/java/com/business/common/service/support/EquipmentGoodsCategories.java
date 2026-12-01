package com.business.common.service.support;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Loại hàng "thiết bị / vật tư" — AP_DOMAIN {@code TYPE = 'EQUIPMENT_GOODS_CATEGORY'}, {@code CODE} = mã
 * {@code GOODS_CATEGORY.CATEGORY_CODE} (so không phân biệt hoa/thường). Thay các điều kiện cứng "mã bắt đầu VT" / {@code = 'VT'} /
 * {@code LIKE 'VT-%'}. Chưa khai dòng nào ⇒ không loại hàng nào là thiết bị (an toàn: không đoán), health báo thiếu.
 */
@Component
@RequiredArgsConstructor
public class EquipmentGoodsCategories {

    public static final String TYPE = "EQUIPMENT_GOODS_CATEGORY";

    private final ApDomainCatalog catalog;

    /** Mã loại hàng thiết bị, chữ HOA. */
    public Set<String> codes() {
        return catalog.codes(TYPE);
    }

    /** Dạng danh sách cho tham số bind {@code IN (:codes)}; rỗng thì người gọi phải bỏ truy vấn (không bind danh sách rỗng). */
    public List<String> codeList() {
        return List.copyOf(codes());
    }

    public boolean isEquipment(String categoryCode) {
        return categoryCode != null && codes().contains(categoryCode.trim().toUpperCase(Locale.ROOT));
    }
}
