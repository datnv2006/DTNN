package com.fis.inventory.service.impl;

import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.repo.UomNameProjection;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.MinistryQualityCheckCatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Tra cứu danh mục chỉ đọc cho màn kiểm tra chất lượng. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MinistryQualityCheckCatalogServiceImpl implements MinistryQualityCheckCatalogService {

    private static final int STATUS_ACTIVE = 1;
    private static final int MAX_WAREHOUSE_DEPTH = 10;
    private static final String GOODS_SCOPE_MINISTRY = "BO_NGANH";

    private final GoodsCategoryMinistryRepository goodsCategoryMinistryRepository;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final GoodsRepository goodsRepository;
    private final WarehouseRepository warehouseRepository;

    @Override
    public List<QualityOptionDto> getGoodsCategories(String ministryCode) {
        if (ministryCode == null || ministryCode.isBlank()) {
            return getGoodsCategories(
                    goodsCategoryMinistryRepository.findDistinctGoodsCategoryIdsForDtqgMinistries());
        }

        List<Long> categoryIds = goodsCategoryMinistryRepository
                .findDistinctGoodsCategoryIdsByMinistryCode(ministryCode.trim());
        return getGoodsCategories(categoryIds);
    }

    private List<QualityOptionDto> getGoodsCategories(List<Long> categoryIds) {
        if (categoryIds.isEmpty()) {
            return List.of();
        }
        return goodsCategoryRepository
                .findByIdInAndStatusOrderByCategoryNameAsc(categoryIds, STATUS_ACTIVE).stream()
                .map(this::toCategoryOption)
                .toList();
    }

    @Override
    public List<QualityOptionDto> getGoods(Long goodsCategoryId, String ministryCode) {
        List<Goods> goods;
        if (goodsCategoryId != null) {
            boolean categoryInScope = ministryCode == null || ministryCode.isBlank()
                    ? goodsCategoryMinistryRepository
                            .countByGoodsCategoryIdForDtqgMinistries(goodsCategoryId) > 0
                    : goodsCategoryMinistryRepository.existsByGoodsCategoryIdAndMinistryCode(
                            goodsCategoryId, ministryCode.trim());
            if (!categoryInScope) {
                return List.of();
            }
            goods = goodsRepository.findByGoodsCategoryIdAndScopeAndStatusOrderByGoodsNameAsc(
                    goodsCategoryId, GOODS_SCOPE_MINISTRY, STATUS_ACTIVE);
        } else {
            List<Long> categoryIds = ministryCode == null || ministryCode.isBlank()
                    ? goodsCategoryMinistryRepository.findDistinctGoodsCategoryIdsForDtqgMinistries()
                    : goodsCategoryMinistryRepository
                            .findDistinctGoodsCategoryIdsByMinistryCode(ministryCode.trim());
            if (categoryIds.isEmpty()) {
                return List.of();
            }
            goods = goodsRepository.findByGoodsCategoryIdInAndScopeAndStatusOrderByGoodsNameAsc(
                    categoryIds, GOODS_SCOPE_MINISTRY, STATUS_ACTIVE);
        }
        List<String> uomCodes = goods.stream()
                .map(Goods::getUom)
                .filter(code -> code != null && !code.isBlank())
                .distinct()
                .toList();
        Map<String, String> uomNames = uomCodes.isEmpty()
                ? Map.of()
                : goodsRepository.findUomNamesByCodeIn(uomCodes).stream()
                        .collect(Collectors.toMap(UomNameProjection::getCode, UomNameProjection::getName));

        return goods.stream()
                .map(goodsItem -> toGoodsOption(goodsItem, uomNames))
                .toList();
    }

    @Override
    public List<QualityOptionDto> getWarehousesByMinistry(String ministryCode) {
        if (ministryCode == null || ministryCode.isBlank()) {
            return getWarehouseDescendants(warehouseRepository.findDtqgMinistryRoots());
        }
        Warehouse ministryWarehouse = warehouseRepository
                .findFirstByCodeAndWhLevelIsNullAndParentIdIsNull(ministryCode.trim())
                .orElse(null);
        if (ministryWarehouse == null) {
            return List.of();
        }

        return getWarehouseDescendants(List.of(ministryWarehouse));
    }

    private List<QualityOptionDto> getWarehouseDescendants(List<Warehouse> roots) {
        Set<Long> visitedIds = new LinkedHashSet<>();
        List<Long> frontier = new ArrayList<>();
        for (Warehouse root : roots) {
            if (visitedIds.add(root.getId())) {
                frontier.add(root.getId());
            }
        }
        List<Warehouse> descendants = new ArrayList<>();

        for (int depth = 0; depth < MAX_WAREHOUSE_DEPTH && !frontier.isEmpty(); depth++) {
            List<Long> nextFrontier = new ArrayList<>();
            for (Warehouse child : warehouseRepository.findByParentIdInOrderByCodeAsc(frontier)) {
                if (visitedIds.add(child.getId())) {
                    descendants.add(child);
                    nextFrontier.add(child.getId());
                }
            }
            frontier = nextFrontier;
        }

        if (!frontier.isEmpty()) {
            throw new IllegalStateException("Cây kho vượt quá độ sâu cho phép khi tra cứu kho Bộ/ngành.");
        }
        // Nút gốc Bộ/Ngành không nằm trong danh sách: con trực tiếp của nó là nút trên cùng của cây (parentId = null).
        return descendants.stream()
                .map(warehouse -> toWarehouseOption(warehouse, visitedIds, roots))
                .toList();
    }

    private QualityOptionDto toCategoryOption(GoodsCategory category) {
        return QualityOptionDto.builder()
                .value(category.getId())
                .label(category.getCategoryName())
                .code(category.getCategoryCode())
                .build();
    }

    private QualityOptionDto toGoodsOption(Goods goods, Map<String, String> uomNames) {
        return QualityOptionDto.builder()
                .value(goods.getGoodsId())
                .label(goods.getGoodsName())
                .code(goods.getGoodsCode())
                .uom(goods.getUom() == null ? null : uomNames.getOrDefault(goods.getUom(), goods.getUom()))
                .build();
    }

    private QualityOptionDto toWarehouseOption(Warehouse warehouse, Set<Long> listed, List<Warehouse> roots) {
        boolean parentIsRoot = roots.stream().anyMatch(root -> root.getId().equals(warehouse.getParentId()));
        Long parentId = parentIsRoot || !listed.contains(warehouse.getParentId()) ? null : warehouse.getParentId();
        return QualityOptionDto.builder()
                .value(warehouse.getId())
                .label(warehouse.getName())
                .code(warehouse.getCode())
                .parentId(parentId)
                .build();
    }
}
