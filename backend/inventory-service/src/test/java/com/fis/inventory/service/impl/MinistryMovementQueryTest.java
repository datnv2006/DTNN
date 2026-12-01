package com.fis.inventory.service.impl;

import com.fis.common.enums.SortDirection;
import com.fis.common.model.SortField;
import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.service.MinistryCatalogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tìm nhanh (Bộ/Ngành · Danh mục hàng DTQG · Tên hàng · Kho dự trữ, bỏ dấu) và sắp xếp mặc định của hai màn. */
class MinistryMovementQueryTest {

    private MinistryScopeHelper scope;
    private MinistryCatalogService catalog;
    private MinistryMovementQuery query;
    private Map<Long, QualityOptionDto> warehouses;

    @BeforeEach
    void setUp() {
        scope = mock(MinistryScopeHelper.class);
        catalog = mock(MinistryCatalogService.class);
        GoodsRepository goodsRepository = mock(GoodsRepository.class);
        GoodsCategoryRepository categoryRepository = mock(GoodsCategoryRepository.class);

        warehouses = new LinkedHashMap<>();
        warehouses.put(100L, QualityOptionDto.builder().value(100L).code("K-A1").label("Kho Hà Nội").build());
        warehouses.put(101L, QualityOptionDto.builder().value(101L).code("K-B2").label("Kho Đà Nẵng").build());
        when(catalog.getMinistries()).thenReturn(List.of(MinistryOptionDto.builder().code("BQP").name("Bộ Quốc phòng").build()));
        when(scope.warehouses("BQP")).thenReturn(warehouses);
        when(categoryRepository.findAll()).thenReturn(List.of(
                category(1L, "LT", "Lương thực"), category(2L, "VT", "Vật tư")));
        when(goodsRepository.findByScope("BO_NGANH")).thenReturn(List.of(
                goods(10L, "G1", "Gạo tẻ", 1L), goods(11L, "G2", "Muối ăn", 1L), goods(12L, "G3", "Xăng", 2L)));
        query = new MinistryMovementQuery(scope, catalog, goodsRepository, categoryRepository, TestMessages.vi());
    }

    private static GoodsCategory category(Long id, String code, String name) {
        GoodsCategory c = new GoodsCategory();
        c.setId(id);
        c.setCategoryCode(code);
        c.setCategoryName(name);
        return c;
    }

    private static Goods goods(Long id, String code, String name, Long categoryId) {
        return Goods.builder().goodsId(id).goodsCode(code).goodsName(name).goodsCategoryId(categoryId).build();
    }

    @Test
    void ministryNameMatchesEveryWarehouseOfThatMinistryIgnoringAccents() {
        MinistryMovementQuery.QuickSearchHits hits = query.resolveQuickSearch("bo quoc phong", warehouses);
        assertEquals(Set.of(100L, 101L), hits.warehouseIds());
        assertEquals(Set.of(), hits.goodsIds());
    }

    @Test
    void warehouseNameOrCodeMatchesOnlyThatWarehouse() {
        assertEquals(Set.of(101L), query.resolveQuickSearch("da nang", warehouses).warehouseIds());
        assertEquals(Set.of(100L), query.resolveQuickSearch("k-a1", warehouses).warehouseIds());
    }

    @Test
    void categoryNameMatchesEveryGoodsOfThatCategory() {
        MinistryMovementQuery.QuickSearchHits hits = query.resolveQuickSearch("luong thuc", warehouses);
        assertEquals(Set.of(10L, 11L), hits.goodsIds());
        assertEquals(Set.of(), hits.warehouseIds());
    }

    @Test
    void goodsNameMatchesThatGoods() {
        assertEquals(Set.of(12L), query.resolveQuickSearch("XANG", warehouses).goodsIds());
    }

    @Test
    void exportTypeIsNotPartOfQuickSearch() {
        MinistryMovementQuery.QuickSearchHits hits = query.resolveQuickSearch("ban", warehouses);
        assertEquals(Set.of(), hits.warehouseIds());
        assertEquals(Set.of(), hits.goodsIds());
        verify(catalog, never()).getMethods(any());
    }

    private org.springframework.data.domain.Pageable pageOf(int page, int size) {
        com.fis.common.model.request.SearchRequest<Object> request = new com.fis.common.model.request.SearchRequest<>();
        com.fis.common.model.Pagination p = new com.fis.common.model.Pagination();
        p.setPage(page);
        p.setSize(size);
        request.setPagination(p);
        return query.pageable(request);
    }

    @Test
    void pageSizeIsClampedToOneToHundredAndNonPositiveFallsBackToTen() {
        assertEquals(10, pageOf(1, 0).getPageSize());
        assertEquals(10, pageOf(1, -5).getPageSize());
        assertEquals(100, pageOf(1, 100000).getPageSize());
        assertEquals(25, pageOf(2, 25).getPageSize());
        assertEquals(1, pageOf(2, 25).getPageNumber());
    }

    @Test
    void defaultSortIsCreatedAtDescThenMovementIdDesc() {
        Sort expected = Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "movementId"));
        assertEquals(expected, query.sort(null));
        assertEquals(expected, query.sort(List.of()));
    }

    @Test
    void clientSortIsMappedToEntityPropertyWithMovementIdTieBreak() {
        SortField byDate = new SortField();
        byDate.setField("importDate");
        byDate.setDirection(SortDirection.ASC);
        assertEquals(Sort.by(Sort.Direction.ASC, "movementDate").and(Sort.by(Sort.Direction.DESC, "movementId")),
                query.sort(List.of(byDate)));
    }

    @Test
    void sortOnColumnsThatAreNotStockMovementPropertiesFallsBackToDefault() {
        SortField byName = new SortField();
        byName.setField("ministryName");
        assertEquals(query.sort(null), query.sort(List.of(byName)));
    }

    @Test
    void keywordLongerThan100CharactersIsRejected() {
        MinistryMovementQuery.Criteria c = new MinistryMovementQuery.Criteria(MinistryDirection.IMPORT, null, null, null,
                null, null, null, null, "x".repeat(101));
        jakarta.validation.ValidationException e = org.junit.jupiter.api.Assertions.assertThrows(
                jakarta.validation.ValidationException.class, () -> query.build(c));
        assertEquals("Từ khóa tìm kiếm không được vượt quá 100 ký tự.", e.getMessage());
    }

    @Test
    void exportAboveTheRowCapAsksToNarrowTheFilter() {
        query.assertExportSize(MinistryMovementQuery.MAX_EXPORT_ROWS);
        jakarta.validation.ValidationException e = org.junit.jupiter.api.Assertions.assertThrows(
                jakarta.validation.ValidationException.class,
                () -> query.assertExportSize(MinistryMovementQuery.MAX_EXPORT_ROWS + 1L));
        assertEquals("Có hơn 50000 dòng theo điều kiện lọc hiện tại, vui lòng thu hẹp điều kiện lọc trước khi xuất",
                e.getMessage());
    }

    @Test
    void userTextIsStrippedOfLineBreaksBeforeLogging() {
        assertEquals("a b c", MinistryMovementQuery.logSafe("a\r\nb\nc"));
        assertEquals(null, MinistryMovementQuery.logSafe(null));
    }
}
