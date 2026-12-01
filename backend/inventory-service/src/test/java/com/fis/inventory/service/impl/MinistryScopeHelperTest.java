package com.fis.inventory.service.impl;

import com.fis.core.exception.NotFoundException;
import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.repository.StockMovementRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.MinistryCatalogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Bộ/Ngành của bản ghi suy từ nút gốc cây kho; chỉ Bộ có cờ DTQG, không bao giờ nhánh Bộ Tài chính / Cục. */
class MinistryScopeHelperTest {

    private StockMovementRepository movements;
    private MinistryScopeHelper scope;

    private static Warehouse node(long id, String code, Long parentId, String level) {
        Warehouse w = new Warehouse();
        w.setId(id);
        w.setCode(code);
        w.setParentId(parentId);
        w.setWhLevel(level);
        return w;
    }

    @BeforeEach
    void setUp() {
        MinistryCatalogService catalog = mock(MinistryCatalogService.class);
        when(catalog.getMinistries()).thenReturn(List.of(MinistryOptionDto.builder().code("BQP").build()));
        when(catalog.getMethods("EXPORT")).thenReturn(List.of(MinistryOptionDto.builder().code("XUAT_BAN").build()));
        when(catalog.getMethods("IMPORT")).thenReturn(List.of(MinistryOptionDto.builder().code("NHAP_MUA").build()));
        WarehouseRepository warehouses = mock(WarehouseRepository.class);
        Warehouse bqp = node(1L, "BQP", null, null);
        Warehouse bqpKho = node(2L, "K1", 1L, "BRANCH");
        Warehouse btc = node(10L, "BTC", null, null);
        Warehouse cuc = node(11L, "CUC", 10L, null);
        Warehouse cucKho = node(12L, "K9", 11L, "BRANCH");
        Map<Long, Warehouse> all = Map.of(1L, bqp, 2L, bqpKho, 10L, btc, 11L, cuc, 12L, cucKho);
        when(warehouses.findByIdIn(anyList())).thenAnswer(inv -> {
            List<Long> ids = inv.getArgument(0);
            return ids.stream().map(all::get).filter(java.util.Objects::nonNull).toList();
        });
        movements = mock(StockMovementRepository.class);
        scope = new MinistryScopeHelper(catalog, warehouses, movements, TestMessages.vi());
    }

    private StockMovement movement(long id, String type, String status, Long warehouseId) {
        StockMovement m = StockMovement.builder().movementId(id).movementType(type).movementStatus(status)
                .warehouseId(warehouseId).method("IMPORT".equals(type) ? "NHAP_MUA" : "XUAT_BAN").build();
        when(movements.findById(id)).thenReturn(Optional.of(m));
        return m;
    }

    @Test
    void warehouseOfADtqgMinistryResolvesToItsRootCodeButFinanceBranchDoesNot() {
        Map<Long, String> codes = scope.ministryCodeOf(List.of(2L, 12L, 1L));
        assertEquals(Map.of(2L, "BQP"), codes);
    }

    @Test
    void ministryCodeOutsideTheDtqgCatalogListsNoWarehouses() {
        assertEquals(Map.of(), scope.warehouses("BTC"));
        assertEquals(Map.of(), scope.warehouses("XYZ"));
    }

    @Test
    void loadMovementForUpdateTakesTheRowLockAndAppliesTheSameScopeRules() {
        StockMovement m = StockMovement.builder().movementId(5L).movementType("EXPORT").movementStatus("APPROVED")
                .warehouseId(2L).method("XUAT_BAN").build();
        when(movements.lockById(5L)).thenReturn(Optional.of(m));
        when(movements.lockById(6L)).thenReturn(Optional.empty());

        assertSame(m, scope.loadMovementForUpdate(5L, MinistryDirection.EXPORT));
        assertThrows(NotFoundException.class, () -> scope.loadMovementForUpdate(6L, MinistryDirection.EXPORT));
    }

    @Test
    void loadMovementReturnsApprovedMovementOfTheRightKindInsideAMinistry() {
        StockMovement m = movement(5L, "EXPORT", "APPROVED", 2L);
        assertSame(m, scope.loadMovement(5L, MinistryDirection.EXPORT));
    }

    @Test
    void loadMovementHidesCucBranchOtherKindAndCancelledRecords() {
        movement(6L, "EXPORT", "APPROVED", 12L);
        movement(7L, "IMPORT", "APPROVED", 2L);
        movement(8L, "EXPORT", "CANCEL", 2L);
        when(movements.findById(9L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> scope.loadMovement(6L, MinistryDirection.EXPORT));
        assertThrows(NotFoundException.class, () -> scope.loadMovement(7L, MinistryDirection.EXPORT));
        assertThrows(NotFoundException.class, () -> scope.loadMovement(8L, MinistryDirection.EXPORT));
        assertThrows(NotFoundException.class, () -> scope.loadMovement(9L, MinistryDirection.EXPORT));
    }

    @Test
    void movementCreatedByDocumentWorkflowOrWithForeignMethodIsNotVisible() {
        StockMovement withVoucher = movement(21L, "EXPORT", "APPROVED", 2L);
        withVoucher.setVoucherId(1L);
        StockMovement withOrder = movement(22L, "EXPORT", "APPROVED", 2L);
        withOrder.setOrderId(1L);
        StockMovement withDecision = movement(23L, "EXPORT", "APPROVED", 2L);
        withDecision.setDecisionId(1L);
        StockMovement foreignMethod = movement(24L, "EXPORT", "APPROVED", 2L);
        foreignMethod.setMethod("XUAT_KHAC");

        for (long id : new long[]{21L, 22L, 23L, 24L}) {
            assertThrows(NotFoundException.class, () -> scope.loadMovement(id, MinistryDirection.EXPORT));
        }
    }
}
