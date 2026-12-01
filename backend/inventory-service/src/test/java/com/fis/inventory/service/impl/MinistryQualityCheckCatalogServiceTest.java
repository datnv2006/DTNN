package com.fis.inventory.service.impl;

import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.model.repo.UomNameProjection;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MinistryQualityCheckCatalogServiceTest {

    private GoodsCategoryMinistryRepository categoryMinistryRepository;
    private GoodsRepository goodsRepository;
    private MinistryQualityCheckCatalogServiceImpl service;

    @BeforeEach
    void setUp() {
        categoryMinistryRepository = mock(GoodsCategoryMinistryRepository.class);
        GoodsCategoryRepository goodsCategoryRepository = mock(GoodsCategoryRepository.class);
        goodsRepository = mock(GoodsRepository.class);
        WarehouseRepository warehouseRepository = mock(WarehouseRepository.class);
        service = new MinistryQualityCheckCatalogServiceImpl(
                categoryMinistryRepository,
                goodsCategoryRepository,
                goodsRepository,
                warehouseRepository);
    }

    @Test
    void getGoodsReturnsDisplayUnitNameWithEachOption() {
        Goods goods = Goods.builder()
                .goodsId(10L)
                .goodsCode("G-10")
                .goodsName("Gạo")
                .goodsCategoryId(20L)
                .uom("KG")
                .build();
        UomNameProjection uom = mock(UomNameProjection.class);
        when(categoryMinistryRepository.countByGoodsCategoryIdForDtqgMinistries(20L)).thenReturn(1L);
        when(goodsRepository.findByGoodsCategoryIdAndScopeAndStatusOrderByGoodsNameAsc(20L, "BO_NGANH", 1))
                .thenReturn(List.of(goods));
        when(goodsRepository.findUomNamesByCodeIn(List.of("KG"))).thenReturn(List.of(uom));
        when(uom.getCode()).thenReturn("KG");
        when(uom.getName()).thenReturn("Kilogram");

        List<QualityOptionDto> options = service.getGoods(20L, null);

        assertThat(options).singleElement().satisfies(option -> {
            assertThat(option.getValue()).isEqualTo(10L);
            assertThat(option.getLabel()).isEqualTo("Gạo");
            assertThat(option.getCode()).isEqualTo("G-10");
            assertThat(option.getUom()).isEqualTo("Kilogram");
        });
    }

    @Test
    void getGoodsFallsBackToUnitCodeWhenDisplayNameIsNotConfigured() {
        Goods goods = Goods.builder()
                .goodsId(10L)
                .goodsName("Gạo")
                .goodsCategoryId(20L)
                .uom("KG")
                .build();
        when(categoryMinistryRepository.countByGoodsCategoryIdForDtqgMinistries(20L)).thenReturn(1L);
        when(goodsRepository.findByGoodsCategoryIdAndScopeAndStatusOrderByGoodsNameAsc(20L, "BO_NGANH", 1))
                .thenReturn(List.of(goods));
        when(goodsRepository.findUomNamesByCodeIn(List.of("KG"))).thenReturn(List.of());

        List<QualityOptionDto> options = service.getGoods(20L, null);

        assertThat(options).singleElement().extracting(QualityOptionDto::getUom).isEqualTo("KG");
    }
}
