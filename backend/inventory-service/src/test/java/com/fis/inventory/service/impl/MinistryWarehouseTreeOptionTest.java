package com.fis.inventory.service.impl;

import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.WarehouseRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Danh sách kho của một Bộ/Ngành kèm parentId để FE dựng ô chọn cây Kho dự trữ. */
class MinistryWarehouseTreeOptionTest {

    private static Warehouse node(long id, String code, Long parentId) {
        Warehouse w = new Warehouse();
        w.setId(id);
        w.setCode(code);
        w.setName("Kho " + code);
        w.setParentId(parentId);
        return w;
    }

    @Test
    void parentIdLinksNodesInsideTheMinistryTreeAndIsNullForTopNodes() {
        WarehouseRepository warehouses = mock(WarehouseRepository.class);
        Warehouse root = node(1L, "BQP", null);
        when(warehouses.findFirstByCodeAndWhLevelIsNullAndParentIdIsNull("BQP")).thenReturn(Optional.of(root));
        when(warehouses.findByParentIdInOrderByCodeAsc(List.of(1L))).thenReturn(List.of(node(2L, "CC1", 1L)));
        when(warehouses.findByParentIdInOrderByCodeAsc(List.of(2L))).thenReturn(List.of(node(3L, "DK1", 2L)));
        when(warehouses.findByParentIdInOrderByCodeAsc(List.of(3L))).thenReturn(List.of());
        MinistryQualityCheckCatalogServiceImpl catalog = new MinistryQualityCheckCatalogServiceImpl(
                mock(GoodsCategoryMinistryRepository.class), mock(GoodsCategoryRepository.class),
                mock(GoodsRepository.class), warehouses);

        List<QualityOptionDto> options = catalog.getWarehousesByMinistry("BQP");

        assertEquals(2, options.size());
        assertEquals(2L, options.get(0).getValue());
        assertNull(options.get(0).getParentId());
        assertEquals(3L, options.get(1).getValue());
        assertEquals(2L, options.get(1).getParentId());
    }
}
