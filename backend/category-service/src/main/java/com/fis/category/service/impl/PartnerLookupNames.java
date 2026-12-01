package com.fis.category.service.impl;

import com.fis.category.repository.partner.PartnerCatalogRepository;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.fis.category.service.impl.PartnerValues.str;
import static com.fis.category.service.impl.PartnerValues.toLong;

/**
 * Bảng tra mã/tên dùng chung cho một lượt gọi API dữ liệu xuất cấp: kho (ID → mã, tên), hàng (ID → mã, tên), ĐVT
 * (mã → tên). Nạp 1 lần cho mọi phiếu — không truy vấn theo từng dòng.
 *
 * @since 22/10/2026
 */
final class PartnerLookupNames {

    private static final List<String> WAREHOUSE_KEYS = List.of("BRANCH_UNIT_ID", "STOREHOUSE_ID");

    private final Map<Long, String[]> warehouses;
    private final Map<Long, String[]> goods;
    private final Map<String, String> uoms;

    private PartnerLookupNames(Map<Long, String[]> warehouses, Map<Long, String[]> goods, Map<String, String> uoms) {
        this.warehouses = warehouses;
        this.goods = goods;
        this.uoms = uoms;
    }

    /** Gom ID kho ở phần đầu phiếu + ID hàng, mã ĐVT ở ô lưới rồi tra 1 lượt. */
    static PartnerLookupNames load(PartnerCatalogRepository repository, Map<Long, Map<String, String>> attrs,
                                   Map<Long, Map<Integer, Map<String, String>>> grid) {
        Set<Long> warehouseIds = new LinkedHashSet<>();
        Set<Long> goodsIds = new LinkedHashSet<>();
        Set<String> uomCodes = new LinkedHashSet<>();
        attrs.values().forEach(a -> WAREHOUSE_KEYS.forEach(k -> add(warehouseIds, toLong(a.get(k)))));
        grid.values().forEach(rows -> rows.values().forEach(c -> {
            add(goodsIds, toLong(c.get("GOODS_ID")));
            add(uomCodes, str(c.get("UOM")));
        }));
        return new PartnerLookupNames(
                codeNames(warehouseIds.isEmpty() ? List.of() : repository.warehousesById(warehouseIds)),
                codeNames(goodsIds.isEmpty() ? List.of() : repository.goodsById(goodsIds)),
                domain(repository, "UNIT", uomCodes));
    }

    /** {mã, tên} của nút kho theo ID dạng chuỗi; null nếu trống/không có. */
    String[] warehouse(String id) {
        return warehouses.get(toLong(id));
    }

    String[] goods(String id) {
        return goods.get(toLong(id));
    }

    /** Tên ĐVT; chưa khai trong danh mục thì giữ nguyên mã. */
    String uom(String code) {
        String c = str(code);
        return c == null ? null : uoms.getOrDefault(c, c);
    }

    private static Map<String, String> domain(PartnerCatalogRepository repository, String type, Collection<String> codes) {
        Map<String, String> map = new HashMap<>();
        if (!codes.isEmpty()) {
            repository.domainNames(type, codes).forEach(r -> map.put(str(r[0]), str(r[1])));
        }
        return map;
    }

    /** [ID, CODE, NAME] → ID → {CODE, NAME}. */
    private static Map<Long, String[]> codeNames(List<Object[]> rows) {
        Map<Long, String[]> map = new HashMap<>();
        rows.forEach(r -> map.put(toLong(r[0]), new String[]{str(r[1]), str(r[2])}));
        return map;
    }

    private static <T> void add(Set<T> set, T value) {
        if (value != null) {
            set.add(value);
        }
    }
}
