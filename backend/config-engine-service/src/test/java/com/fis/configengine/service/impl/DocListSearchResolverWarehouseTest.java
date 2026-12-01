package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocTypeListCol;
import com.fis.configengine.model.request.DocHeaderFilterRequest;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeListColRepository;
import com.fis.configengine.repository.WarehouseRepository;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tìm nhanh theo TÊN Điểm kho · Ngăn · Lô (md BBHD:49, checklist 7.5): các khoá này lưu ID nút WAREHOUSE nên tên từ khoá được
 * tra ngược ra ID; khoá chữ thường (Số BB…) giữ so khớp chữ.
 */
class DocListSearchResolverWarehouseTest {

    private DocTypeListColRepository listCols;
    private WarehouseRepository warehouses;
    private DocListSearchResolver resolver;

    @BeforeEach
    void setUp() {
        listCols = mock(DocTypeListColRepository.class);
        warehouses = mock(WarehouseRepository.class);
        DocFieldKeyRepository keys = mock(DocFieldKeyRepository.class);
        when(keys.findByFieldKeyIn(any())).thenReturn(List.<DocFieldKey>of());
        resolver = new DocListSearchResolver(listCols, keys, warehouses, mock(MessageHelper.class),
                mock(com.fis.configengine.service.DocTypePolicyService.class));
    }

    private static DocTypeListCol quick(String key) {
        return DocTypeListCol.builder().fieldKey(key).inQuickSearch(1).build();
    }

    private static DocHeaderFilterRequest filter(String keyword) {
        DocHeaderFilterRequest filter = new DocHeaderFilterRequest();
        filter.setDocTypeCode("BBHD");
        filter.setKeyword(keyword);
        return filter;
    }

    @Test
    void warehouseNameKeywordIsLookedUpOnceForAllWarehouseKeys() {
        when(listCols.findActiveByDocTypeCode("BBHD")).thenReturn(List.of(
                quick("DOC_NO"), quick("WAREHOUSE_ID"), quick("COMPARTMENT_ID"), quick("LOT_ID")));
        when(warehouses.findActiveIdsByNameContaining("Hà Đông")).thenReturn(List.of(5L, 9L));

        assertThat(resolver.resolve(filter(" Hà Đông "))).isNotNull();

        verify(warehouses).findActiveIdsByNameContaining("Hà Đông");
    }

    @Test
    void noWarehouseLookupWhenNoWarehouseKeyIsQuickSearchable() {
        when(listCols.findActiveByDocTypeCode("BBHD")).thenReturn(List.of(quick("DOC_NO"), quick("DECISION_NO")));

        resolver.resolve(filter("QD"));

        verify(warehouses, never()).findActiveIdsByNameContaining(any());
    }

    @Test
    void noWarehouseLookupWhenKeywordIsBlank() {
        when(listCols.findActiveByDocTypeCode("BBHD")).thenReturn(List.of(quick("WAREHOUSE_ID")));

        resolver.resolve(filter("   "));

        verify(warehouses, never()).findActiveIdsByNameContaining(any());
    }

    @Test
    void warehouseKeysAreTheIdKeysOfTheWarehouseTree() {
        assertThat(DocListSearchResolver.WAREHOUSE_ID_KEYS)
                .containsExactlyInAnyOrder("WAREHOUSE_ID", "STOREHOUSE_ID", "COMPARTMENT_ID", "LOT_ID", "BRANCH_UNIT_ID");
    }
}
