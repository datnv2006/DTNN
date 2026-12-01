package com.fis.inventory.service.impl;

import com.business.common.repository.ApDomainRepository;
import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.service.MinistryQualityCheckCatalogService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MinistryCatalogServiceImplTest {

    @Test
    void goodsOptionsCarryTheUomNameNotTheCode() {
        GoodsRepository goodsRepository = mock(GoodsRepository.class);
        when(goodsRepository.findByGoodsCategoryIdAndScopeAndStatusOrderByGoodsCodeAsc(1L, "BO_NGANH", 1)).thenReturn(List.of(
                Goods.builder().goodsId(10L).goodsCode("G1").goodsName("Gạo").uom("KG").build(),
                Goods.builder().goodsId(11L).goodsCode("G2").goodsName("Muối").uom("TAN").build(),
                Goods.builder().goodsId(12L).goodsCode("G3").goodsName("Khác").uom(null).build()));
        when(goodsRepository.findUomNameByCode("KG")).thenReturn("Ki-lô-gam");
        when(goodsRepository.findUomNameByCode("TAN")).thenReturn(null);
        MinistryCatalogServiceImpl catalog = new MinistryCatalogServiceImpl(mock(ApDomainRepository.class),
                mock(GoodsCategoryMinistryRepository.class), mock(GoodsCategoryRepository.class),
                goodsRepository, mock(MinistryQualityCheckCatalogService.class), TestMessages.vi(), TestCatalogs.apDomain());

        List<MinistryOptionDto> goods = catalog.getGoods(1L);

        assertEquals("Ki-lô-gam", goods.get(0).getUom());
        assertEquals("TAN", goods.get(1).getUom());
        assertEquals(null, goods.get(2).getUom());
    }
}
