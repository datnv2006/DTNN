package com.fis.category.service.impl;

import com.fis.category.dto.partner.PartnerCodeNameDto;
import com.fis.category.dto.partner.PartnerGoodsCategoryDto;
import com.fis.category.dto.partner.PartnerGoodsDto;
import com.fis.category.dto.partner.PartnerUomDto;
import com.fis.category.dto.partner.PartnerWarehouseDto;
import com.fis.category.repository.partner.PartnerCatalogRepository;
import com.fis.category.service.PartnerCatalogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.fis.category.service.impl.PartnerValues.str;
import static com.fis.category.service.impl.PartnerValues.toLong;

/**
 * 4 API danh mục cung cấp cho Liên danh.
 *
 * @since 22/10/2026
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PartnerCatalogServiceImpl implements PartnerCatalogService {

    static final String UNIT_TYPE = "UNIT";

    private final PartnerCatalogRepository repository;

    @Override
    public List<PartnerGoodsDto> goods(String categoryCode) {
        List<PartnerGoodsDto> result = repository.goods(str(categoryCode)).stream().map(r -> PartnerGoodsDto.builder()
                .goodsCode(str(r[1])).goodsName(str(r[2])).uomCode(str(r[4])).uomName(str(r[5])).categoryCode(str(r[6])).categoryName(str(r[7]))
                .build()).toList();
        log.info("Liên danh lấy danh mục hàng: loại={}, {} dòng", categoryCode, result.size());
        return result;
    }

    @Override
    public List<PartnerGoodsCategoryDto> goodsCategories() {
        Map<Long, List<PartnerCodeNameDto>> ministries = new LinkedHashMap<>();
        for (Object[] r : repository.ministries()) {
            String code = str(r[1]);
            String name = str(r[2]);
            ministries.computeIfAbsent(toLong(r[0]), k -> new ArrayList<>())
                    .add(new PartnerCodeNameDto(code, name == null ? code : name));
        }
        List<PartnerGoodsCategoryDto> result = repository.categories().stream().map(r -> {
            Long id = toLong(r[0]);
            return PartnerGoodsCategoryDto.builder().categoryCode(str(r[1])).categoryName(str(r[2]))
                    .ministries(ministries.getOrDefault(id, List.of())).build();
        }).toList();
        log.info("Liên danh lấy danh mục loại hàng: {} dòng", result.size());
        return result;
    }

    @Override
    public List<PartnerWarehouseDto> warehouses(String whLevel) {
        List<PartnerWarehouseDto> result = repository.warehouses(str(whLevel)).stream()
                .map(r -> PartnerWarehouseDto.builder().warehouseCode(str(r[1])).warehouseName(str(r[2]))
                        .parentCode(str(r[5])).parentName(str(r[6])).build())
                .toList();
        log.info("Liên danh lấy danh mục kho: cấp={}, {} dòng", whLevel, result.size());
        return result;
    }

    @Override
    public List<PartnerUomDto> uoms() {
        List<PartnerUomDto> result = repository.domain(UNIT_TYPE).stream()
                .map(r -> PartnerUomDto.builder().id(toLong(r[0])).type(str(r[1])).code(str(r[2])).name(str(r[3]))
                        .value(str(r[4])).description(str(r[5])).build())
                // Mã UNIT là số dạng chuỗi: SQL ORDER BY CODE ra 0, 1, 10, 11, …, 2 — xếp lại theo giá trị số
                .sorted(java.util.Comparator.comparing((PartnerUomDto u) -> numericCode(u.getCode()),
                        java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .toList();
        log.info("Liên danh lấy danh mục đơn vị tính: {} dòng", result.size());
        return result;
    }

    /** Mã dạng số ⇒ giá trị số; mã chữ ⇒ {@code null} (xếp cuối). */
    private static Integer numericCode(String code) {
        return code != null && code.matches("\\d{1,9}") ? Integer.valueOf(code) : null;
    }
}
