package com.fis.inventory.service.impl;

import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.service.MinistryCatalogService;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Danh mục tra cứu cho MỘT lượt kiểm tra: form chỉ tra vài mục, Nhập từ file dùng lại một context cho mọi dòng nên
 * mỗi (Bộ, danh mục) chỉ truy vấn một lần.
 */
final class MinistryCheckContext {

    final MinistryDirection direction;
    /** Tham số N: khoảng ngày hợp lệ khi nhập liệu. */
    final int validDays;
    final LocalDate today = MinistryDates.today();

    private final MinistryCatalogService catalog;
    private List<MinistryOptionDto> ministries;
    private List<MinistryOptionDto> methods;
    private final Map<String, List<MinistryOptionDto>> categoriesOfMinistry = new HashMap<>();
    private final Map<Long, List<MinistryOptionDto>> goodsOfCategory = new HashMap<>();
    private final Map<String, List<QualityOptionDto>> warehousesOfMinistry = new HashMap<>();

    MinistryCheckContext(MinistryCatalogService catalog, MinistryDirection direction, int validDays) {
        this.catalog = catalog;
        this.direction = direction;
        this.validDays = validDays;
    }

    LocalDate earliestDate() {
        return today.minusDays(validDays);
    }

    List<MinistryOptionDto> ministries() {
        if (ministries == null) {
            ministries = catalog.getMinistries();
        }
        return ministries;
    }

    List<MinistryOptionDto> methods() {
        if (methods == null) {
            methods = catalog.getMethods(direction.methodDirection());
        }
        return methods;
    }

    List<MinistryOptionDto> categories(String ministryCode) {
        return categoriesOfMinistry.computeIfAbsent(ministryCode, catalog::getCategories);
    }

    List<MinistryOptionDto> goods(Long categoryId) {
        return goodsOfCategory.computeIfAbsent(categoryId, catalog::getGoods);
    }

    List<QualityOptionDto> warehouses(String ministryCode) {
        return warehousesOfMinistry.computeIfAbsent(ministryCode, catalog::getWarehouses);
    }

    boolean hasMinistry(String code) {
        return ministries().stream().anyMatch(m -> code.equals(m.getCode()));
    }

    boolean hasMethod(String code) {
        return methods().stream().anyMatch(m -> code.equals(m.getCode()));
    }

    boolean hasCategory(String ministryCode, Long categoryId) {
        return categories(ministryCode).stream().anyMatch(c -> Objects.equals(c.getId(), categoryId));
    }

    boolean hasGoods(Long categoryId, Long goodsId) {
        return goods(categoryId).stream().anyMatch(g -> Objects.equals(g.getId(), goodsId));
    }

    boolean hasWarehouse(String ministryCode, Long warehouseId) {
        return warehouses(ministryCode).stream().anyMatch(w -> Objects.equals(w.getValue(), warehouseId));
    }
}
