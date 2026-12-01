package com.fis.inventory.service.impl;

import com.fis.inventory.dto.MinistryExportDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.MinistryExportMapper;
import com.fis.inventory.repository.DocumentLinkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Dựng dòng hiển thị Xuất hàng Bộ/Ngành: trường phẳng qua MapStruct, phần suy từ danh mục lấy từ {@link MinistryLookup}. */
@Component
@RequiredArgsConstructor
class MinistryExportAssembler {

    private final MinistryExportMapper mapper;
    private final MinistryLookupLoader lookupLoader;
    private final DocumentLinkRepository linkRepository;

    List<MinistryExportDto> toDtos(List<StockMovement> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        MinistryLookup lookup = lookupLoader.load(rows, MinistryDirection.EXPORT);
        Map<Long, Integer> docCounts = documentCounts(rows);
        List<MinistryExportDto> out = new ArrayList<>(rows.size());
        for (StockMovement m : rows) {
            MinistryExportDto dto = mapper.toDto(m);
            dto.setMinistryCode(lookup.ministryCode(m));
            dto.setMinistryName(lookup.ministryName(m));
            dto.setMethodName(lookup.methodName(m));
            GoodsCategory category = lookup.categoryOf(m);
            if (category != null) {
                dto.setGoodsCategoryId(category.getId());
                dto.setGoodsCategoryLabel(label(category.getCategoryCode(), category.getCategoryName()));
            }
            Goods goods = lookup.goodsOf(m);
            if (goods != null) {
                dto.setGoodsLabel(label(goods.getGoodsCode(), goods.getGoodsName()));
            }
            dto.setUom(lookup.uomName(m));
            dto.setQty(lookup.qty(m));
            dto.setUnitPrice(lookup.unitPrice(m));
            dto.setAmount(lookup.amount(m));
            Warehouse warehouse = lookup.warehouseOf(m);
            if (warehouse != null) {
                dto.setWarehouseLabel(label(warehouse.getCode(), warehouse.getName()));
            }
            dto.setDocumentCount(docCounts.getOrDefault(m.getMovementId(), 0));
            dto.setLocked(lookup.locked(m));
            out.add(dto);
        }
        return out;
    }

    private Map<Long, Integer> documentCounts(List<StockMovement> rows) {
        List<Long> ids = rows.stream().map(StockMovement::getMovementId).toList();
        Map<Long, Integer> counts = new HashMap<>();
        Chunks.apply(ids, chunk -> linkRepository.countByObjectIds(MinistryDirection.EXPORT.attachmentType,
                        MinistryAttachments.LINK_ROLE, chunk))
                .forEach(r -> counts.put(((Number) r[0]).longValue(), ((Number) r[1]).intValue()));
        return counts;
    }

    private static String label(String code, String name) {
        return code == null ? name : code + " — " + name;
    }
}
