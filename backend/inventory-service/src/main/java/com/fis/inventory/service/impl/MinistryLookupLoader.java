package com.fis.inventory.service.impl;

import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.entity.StockMovementDetail;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.StockMovementDetailRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.MinistryCatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Nạp {@link MinistryLookup} cho một trang bản ghi bằng vài truy vấn theo lô. */
@Component
@RequiredArgsConstructor
class MinistryLookupLoader {

    private final StockMovementDetailRepository detailRepository;
    private final GoodsRepository goodsRepository;
    private final GoodsCategoryRepository categoryRepository;
    private final WarehouseRepository warehouseRepository;
    private final MinistryCatalogService catalog;
    private final MinistryScopeHelper scope;

    MinistryLookup load(List<StockMovement> movements, MinistryDirection direction) {
        List<Long> movementIds = movements.stream().map(StockMovement::getMovementId).toList();
        Map<Long, StockMovementDetail> firstLine = new HashMap<>();
        Chunks.apply(movementIds, detailRepository::findByMovementIdIn).forEach(d -> firstLine.putIfAbsent(d.getMovementId(), d));

        List<Long> goodsIds = movements.stream().map(StockMovement::getGoodsId).filter(Objects::nonNull).distinct().toList();
        Map<Long, Goods> goods = Chunks.apply(goodsIds, goodsRepository::findByGoodsIdIn).stream()
                .collect(Collectors.toMap(Goods::getGoodsId, Function.identity(), (a, b) -> a));
        List<Long> categoryIds = goods.values().stream().map(Goods::getGoodsCategoryId).filter(Objects::nonNull)
                .distinct().toList();
        Map<Long, GoodsCategory> categories = Chunks.apply(categoryIds, categoryRepository::findByIdIn).stream()
                .collect(Collectors.toMap(GoodsCategory::getId, Function.identity(), (a, b) -> a));
        List<Long> warehouseIds = movements.stream().map(StockMovement::getWarehouseId).filter(Objects::nonNull)
                .distinct().toList();
        Map<Long, Warehouse> warehouses = Chunks.apply(warehouseIds, warehouseRepository::findByIdIn).stream()
                .collect(Collectors.toMap(Warehouse::getId, Function.identity(), (a, b) -> a));

        return new MinistryLookup(firstLine, goods, categories, warehouses, scope.ministryCodeOf(warehouseIds),
                names(catalog.getMinistries()), names(catalog.getMethods(direction.methodDirection())),
                uomNames(goods.values()), catalog.getParams().get("lockDays"));
    }

    private Map<String, String> uomNames(java.util.Collection<Goods> goods) {
        Map<String, String> out = new HashMap<>();
        for (Goods g : goods) {
            if (g.getUom() != null) {
                out.computeIfAbsent(g.getUom(), code -> Objects.requireNonNullElse(goodsRepository.findUomNameByCode(code), code));
            }
        }
        return out;
    }

    private static Map<String, String> names(List<MinistryOptionDto> options) {
        return options.stream().collect(Collectors.toMap(MinistryOptionDto::getCode, MinistryOptionDto::getName, (a, b) -> a));
    }
}
