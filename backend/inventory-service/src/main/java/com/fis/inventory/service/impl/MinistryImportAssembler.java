package com.fis.inventory.service.impl;

import com.fis.inventory.dto.MinistryImportDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.MinistryImportMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Dựng dòng hiển thị Nhập hàng Bộ/Ngành: trường phẳng qua MapStruct, phần suy từ danh mục lấy từ {@link MinistryLookup}. */
@Component
@RequiredArgsConstructor
class MinistryImportAssembler {

    private final MinistryImportMapper mapper;
    private final MinistryLookupLoader lookupLoader;

    List<MinistryImportDto> toDtos(List<StockMovement> movements) {
        if (movements.isEmpty()) {
            return List.of();
        }
        MinistryLookup lookup = lookupLoader.load(movements, MinistryDirection.IMPORT);
        List<MinistryImportDto> out = new ArrayList<>(movements.size());
        for (StockMovement m : movements) {
            MinistryImportDto dto = mapper.toDto(m);
            dto.setMinistryCode(lookup.ministryCode(m));
            dto.setMinistryName(lookup.ministryName(m));
            dto.setMethodName(lookup.methodName(m));
            GoodsCategory category = lookup.categoryOf(m);
            if (category != null) {
                dto.setGoodsCategoryId(category.getId());
                dto.setGoodsCategoryCode(category.getCategoryCode());
                dto.setGoodsCategoryName(category.getCategoryName());
            }
            Goods goods = lookup.goodsOf(m);
            if (goods != null) {
                dto.setGoodsCode(goods.getGoodsCode());
                dto.setGoodsName(goods.getGoodsName());
            }
            dto.setUom(lookup.uomName(m));
            dto.setQty(lookup.qty(m));
            dto.setUnitPrice(lookup.unitPrice(m));
            dto.setAmount(lookup.amount(m));
            Warehouse warehouse = lookup.warehouseOf(m);
            if (warehouse != null) {
                dto.setWarehouseCode(warehouse.getCode());
                dto.setWarehouseName(warehouse.getName());
            }
            dto.setLocked(lookup.locked(m));
            out.add(dto);
        }
        return out;
    }
}
