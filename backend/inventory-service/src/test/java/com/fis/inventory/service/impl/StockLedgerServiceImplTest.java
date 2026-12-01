package com.fis.inventory.service.impl;

import com.fis.core.exception.BadRequestException;
import com.fis.inventory.entity.StockInventory;
import com.fis.inventory.entity.StockInventoryDetail;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.entity.StockMovementDetail;
import com.fis.inventory.model.request.StockLedgerPostRequest;
import com.fis.inventory.repository.StockInventoryDetailRepository;
import com.fis.inventory.repository.StockInventoryRepository;
import com.fis.inventory.repository.StockMovementDetailRepository;
import com.fis.inventory.repository.StockMovementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockLedgerServiceImplTest {

    @Mock StockInventoryRepository inventoryRepository;
    @Mock StockInventoryDetailRepository inventoryDetailRepository;
    @Mock StockMovementRepository movementRepository;
    @Mock StockMovementDetailRepository movementDetailRepository;

    StockLedgerServiceImpl service;
    StockInventory inventory;
    StockInventoryDetail lot;

    @BeforeEach
    void setUp() {
        service = new StockLedgerServiceImpl(inventoryRepository, inventoryDetailRepository,
                movementRepository, movementDetailRepository, TestMessages.vi());
        inventory = StockInventory.builder().stockInventoryId(1L).warehouseId(10L).goodsId(20L)
                .totalQty(new BigDecimal("100")).holdQty(BigDecimal.ZERO).build();
        lot = StockInventoryDetail.builder().stockInventoryDetailId(5L).stockInventoryId(1L)
                .qty(new BigDecimal("100")).build();
        when(inventoryRepository.lockByWarehouseIdAndGoodsId(10L, 20L)).thenReturn(Optional.of(inventory));
        when(inventoryRepository.lockById(1L)).thenReturn(Optional.of(inventory));
        when(inventoryRepository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(inventoryDetailRepository.save(any())).thenAnswer(i -> {
            StockInventoryDetail d = i.getArgument(0);
            if (d.getStockInventoryDetailId() == null) d.setStockInventoryDetailId(6L);
            return d;
        });
        when(inventoryDetailRepository.findById(5L)).thenReturn(Optional.of(lot));
        when(movementRepository.save(any())).thenAnswer(i -> {
            StockMovement m = i.getArgument(0);
            if (m.getMovementId() == null) m.setMovementId(99L);
            return m;
        });
    }

    private StockLedgerPostRequest request(String type, String qty, Long lotId) {
        return StockLedgerPostRequest.builder().movementType(type).warehouseId(10L).goodsId(20L).user("u")
                .lines(List.of(StockLedgerPostRequest.Line.builder().stockInventoryDetailId(lotId)
                        .qty(new BigDecimal(qty)).build())).build();
    }

    private StockMovement approved(long id, String type, String totalQty, String balance) {
        return StockMovement.builder().movementId(id).stockInventoryId(1L).movementType(type)
                .totalQty(new BigDecimal(totalQty)).balanceAfter(new BigDecimal(balance)).movementStatus("APPROVED").build();
    }

    private void detailsOf(long lotId, String qty) {
        when(movementDetailRepository.findByMovementId(anyLong())).thenReturn(List.of(
                StockMovementDetail.builder().stockInventoryDetailId(lotId).qty(new BigDecimal(qty)).build()));
    }

    @Test
    void importAddsStockAndRecordsBalance() {
        StockMovement m = service.post(request("IMPORT", "30", null));
        assertEquals("APPROVED", m.getMovementStatus());
        assertEquals(new BigDecimal("130"), m.getBalanceAfter());
        assertEquals(new BigDecimal("130"), inventory.getTotalQty());
        assertEquals(new BigDecimal("30"), m.getTotalQty());
    }

    @Test
    void openingStockIsPostedAsInboundAndCountsInStock() {
        inventory.setTotalQty(BigDecimal.ZERO);
        StockMovement m = service.post(request("OPENING", "60", null));
        assertEquals("OPENING", m.getMovementType());
        assertEquals(new BigDecimal("60"), m.getTotalQty());
        assertEquals(new BigDecimal("60"), m.getBalanceAfter());
        assertEquals(new BigDecimal("60"), inventory.getTotalQty());
        ArgumentCaptor<StockInventoryDetail> lotCaptor = ArgumentCaptor.forClass(StockInventoryDetail.class);
        verify(inventoryDetailRepository).save(lotCaptor.capture());
        assertEquals(new BigDecimal("60"), lotCaptor.getValue().getQty());
    }

    @Test
    void exportStoresNegativeQtyAndKeepsBalanceInvariant() {
        StockMovement m = service.post(request("EXPORT", "40", 5L));
        assertEquals(new BigDecimal("-40"), m.getTotalQty());
        assertEquals(new BigDecimal("60"), m.getBalanceAfter());
        assertEquals(new BigDecimal("100").add(m.getTotalQty()), m.getBalanceAfter());
        assertEquals(new BigDecimal("60"), lot.getQty());
        ArgumentCaptor<List<StockMovementDetail>> cap = ArgumentCaptor.forClass(List.class);
        verify(movementDetailRepository).saveAll(cap.capture());
        assertEquals(new BigDecimal("-40"), cap.getValue().get(0).getQty());
    }

    @Test
    void exportBeyondStockIsBlockedWithExactMessage() {
        StockLedgerPostRequest request = request("EXPORT", "101", 5L);
        BadRequestException ex = assertThrows(BadRequestException.class, () -> service.post(request));
        assertEquals("Số lượng xuất (101) vượt quá tồn kho thực hiện hiện có tại kho đã chọn (100).",
                ex.getMessage());
        assertEquals(new BigDecimal("100"), inventory.getTotalQty());
    }

    @Test
    void unknownMovementTypeIsRejected() {
        StockLedgerPostRequest request = request("TRANSFER", "1", null);
        assertThrows(BadRequestException.class, () -> service.post(request));
    }

    @Test
    void repostOntoExistingRowKeepsMovementIdAndCreatedFields() {
        LocalDateTime at = LocalDateTime.of(2026, 1, 2, 3, 4);
        StockMovement existing = approved(77L, "IMPORT", "10", "10");
        existing.setCreatedAt(at);
        existing.setCreatedBy("old");
        when(movementRepository.findById(77L)).thenReturn(Optional.of(existing));
        StockLedgerPostRequest req = request("IMPORT", "10", null);
        req.setMovementId(77L);

        StockMovement m = service.post(req);

        assertSame(existing, m);
        assertEquals(77L, m.getMovementId());
        assertEquals(at, m.getCreatedAt());
        assertEquals("old", m.getCreatedBy());
        assertEquals("u", m.getUpdatedBy());
        assertEquals(new BigDecimal("110"), m.getBalanceAfter());
    }

    @Test
    void cancelExportRestoresStock() {
        inventory.setTotalQty(new BigDecimal("60"));
        lot.setQty(new BigDecimal("60"));
        StockMovement mv = approved(99L, "EXPORT", "-40", "60");
        when(movementRepository.findById(99L)).thenReturn(Optional.of(mv));
        detailsOf(5L, "-40");

        StockMovement out = service.cancel(99L, "u");

        assertEquals("CANCEL", out.getMovementStatus());
        assertNull(out.getBalanceAfter());
        assertEquals(new BigDecimal("100"), inventory.getTotalQty());
        assertEquals(new BigDecimal("100"), lot.getQty());
    }

    @Test
    void cancelImportRemovesStock() {
        inventory.setTotalQty(new BigDecimal("130"));
        lot.setQty(new BigDecimal("30"));
        when(movementRepository.findById(98L)).thenReturn(Optional.of(approved(98L, "IMPORT", "30", "130")));
        detailsOf(5L, "30");

        StockMovement out = service.cancel(98L, "u");

        assertEquals("CANCEL", out.getMovementStatus());
        assertNull(out.getBalanceAfter());
        assertEquals(new BigDecimal("100"), inventory.getTotalQty());
        assertEquals(new BigDecimal("0"), lot.getQty());
    }

    @Test
    void hardDeleteImportRemovesLotDetailsAndMovementRow() {
        inventory.setTotalQty(new BigDecimal("130"));
        lot.setQty(new BigDecimal("30"));
        when(movementRepository.findById(98L)).thenReturn(Optional.of(approved(98L, "IMPORT", "30", "130")));
        detailsOf(5L, "30");
        when(movementDetailRepository.existsByStockInventoryDetailId(5L)).thenReturn(false);

        service.delete(98L, "u");

        assertEquals(new BigDecimal("100"), inventory.getTotalQty());
        verify(movementDetailRepository).deleteAll(any());
        verify(inventoryDetailRepository).delete(lot);
        verify(movementRepository).deleteById(98L);
    }

    @Test
    void hardDeleteKeepsEmptyLotThatOtherMovementDetailsStillReference() {
        inventory.setTotalQty(new BigDecimal("130"));
        lot.setQty(new BigDecimal("30"));
        when(movementRepository.findById(98L)).thenReturn(Optional.of(approved(98L, "IMPORT", "30", "130")));
        detailsOf(5L, "30");
        when(movementDetailRepository.existsByStockInventoryDetailId(5L)).thenReturn(true);

        service.delete(98L, "u");

        verify(inventoryDetailRepository, never()).delete(any(StockInventoryDetail.class));
        verify(movementRepository).deleteById(98L);
    }

    @Test
    void hardDeleteImportIsBlockedWhenItsLotWasAlreadyPartlyExported() {
        inventory.setTotalQty(new BigDecimal("110"));
        lot.setQty(new BigDecimal("10"));
        when(movementRepository.findById(98L)).thenReturn(Optional.of(approved(98L, "IMPORT", "30", "130")));
        detailsOf(5L, "30");

        BadRequestException e = assertThrows(BadRequestException.class, () -> service.delete(98L, "u"));

        assertTrue(e.getMessage().contains("đã được xuất bớt"));
        assertTrue(!e.getMessage().contains("5"));
        verify(movementRepository, never()).deleteById(anyLong());
        verify(inventoryDetailRepository, never()).delete(any(StockInventoryDetail.class));
    }

    @Test
    void hardDeleteExportGivesStockBackToLotAndDropsRow() {
        inventory.setTotalQty(new BigDecimal("60"));
        lot.setQty(new BigDecimal("60"));
        when(movementRepository.findById(99L)).thenReturn(Optional.of(approved(99L, "EXPORT", "-40", "60")));
        detailsOf(5L, "-40");

        service.delete(99L, "u");

        assertEquals(new BigDecimal("100"), inventory.getTotalQty());
        assertEquals(new BigDecimal("100"), lot.getQty());
        verify(inventoryDetailRepository, never()).delete(any(StockInventoryDetail.class));
        verify(movementRepository).deleteById(99L);
    }

    @Test
    void reverseOfCancelledMovementIsRejected() {
        StockMovement cancelled = approved(55L, "IMPORT", "5", "5");
        cancelled.setMovementStatus("CANCEL");
        when(movementRepository.findById(55L)).thenReturn(Optional.of(cancelled));
        assertThrows(BadRequestException.class, () -> service.reverse(55L, "u"));
    }

    private StockLedgerPostRequest adjustRequest(long movementId, String qty, String price) {
        return StockLedgerPostRequest.builder().movementType("IMPORT").movementId(movementId).warehouseId(10L)
                .goodsId(20L).user("u").lines(List.of(StockLedgerPostRequest.Line.builder()
                        .qty(new BigDecimal(qty)).unitPrice(new BigDecimal(price)).build())).build();
    }

    private StockMovement importedFifty() {
        // Nhập 50 vào lô 5; đã xuất bớt 20 nên lô còn 30, tồn tổng 30 (100 ban đầu coi như đã trừ).
        inventory.setTotalQty(new BigDecimal("30"));
        lot.setQty(new BigDecimal("30"));
        StockMovement mv = approved(70L, "IMPORT", "50", "50");
        mv.setWarehouseId(10L);
        mv.setGoodsId(20L);
        mv.setCreatedBy("old");
        when(movementRepository.findById(70L)).thenReturn(Optional.of(mv));
        detailsOf(5L, "50");
        return mv;
    }

    @Test
    void adjustEditsAnImportThatWasPartlyExportedByTheQuantityDifference() {
        StockMovement mv = importedFifty();

        StockMovement out = service.adjust(adjustRequest(70L, "40", "999"));

        assertSame(mv, out);
        assertEquals(new BigDecimal("20"), lot.getQty());
        assertEquals(new BigDecimal("999"), lot.getUnitPrice());
        assertEquals(new BigDecimal("20"), inventory.getTotalQty());
        assertEquals(new BigDecimal("40"), out.getTotalQty());
        assertEquals("old", out.getCreatedBy());
        verify(movementDetailRepository, never()).deleteAll(any());
        verify(movementRepository, never()).deleteById(anyLong());
    }

    @Test
    void adjustRaisingQuantityAddsStock() {
        importedFifty();
        service.adjust(adjustRequest(70L, "60", "1"));
        assertEquals(new BigDecimal("40"), lot.getQty());
        assertEquals(new BigDecimal("40"), inventory.getTotalQty());
    }

    @Test
    void adjustBelowTheAlreadyExportedAmountIsBlockedWithClearMessage() {
        importedFifty();

        StockLedgerPostRequest request = adjustRequest(70L, "10", "1");
        BadRequestException e = assertThrows(BadRequestException.class, () -> service.adjust(request));

        assertEquals("Không thể giảm số lượng xuống dưới 20: phần hàng này đã được xuất bớt. "
                + "Vui lòng xử lý các bản ghi xuất liên quan trước.", e.getMessage());
        assertEquals(new BigDecimal("30"), lot.getQty());
        assertEquals(new BigDecimal("30"), inventory.getTotalQty());
    }

    @Test
    void adjustOnAnotherWarehouseFallsBackToReverseAndPost() {
        StockMovement mv = importedFifty();
        mv.setWarehouseId(99L);
        inventory.setTotalQty(new BigDecimal("50"));
        lot.setQty(new BigDecimal("50"));

        StockMovement out = service.adjust(adjustRequest(70L, "40", "1"));

        verify(movementDetailRepository).deleteAll(any());
        assertSame(mv, out);
        assertEquals(10L, out.getWarehouseId());
    }

    @Test
    void lockInventoriesLocksInAscendingIdOrderSkippingNullsAndDuplicates() {
        when(inventoryRepository.lockById(anyLong())).thenReturn(Optional.of(inventory));

        service.lockInventories(java.util.Arrays.asList(9L, null, 3L, 9L, 5L));

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(inventoryRepository);
        order.verify(inventoryRepository).lockById(3L);
        order.verify(inventoryRepository).lockById(5L);
        order.verify(inventoryRepository).lockById(9L);
        verify(inventoryRepository, times(3)).lockById(anyLong());
    }

    @Test
    void exportIsCheckedAgainstTotalMinusHoldQuantityWithAvailableInTheMessage() {
        inventory.setHoldQty(new BigDecimal("30"));

        StockLedgerPostRequest request = request("EXPORT", "80", 5L);
        BadRequestException ex = assertThrows(BadRequestException.class, () -> service.post(request));

        assertEquals("Số lượng xuất (80) vượt quá tồn kho thực hiện hiện có tại kho đã chọn (70).", ex.getMessage());
        service.post(request("EXPORT", "70", 5L));
        assertEquals(new BigDecimal("30"), inventory.getTotalQty());
    }

    @Test
    void userFacingLedgerMessagesDoNotLeakInternalIds() {
        when(movementRepository.findById(31415L)).thenReturn(Optional.empty());
        when(inventoryRepository.lockById(27182L)).thenReturn(Optional.empty());
        StockMovement orphan = approved(41L, "IMPORT", "5", "5");
        orphan.setStockInventoryId(27182L);
        when(movementRepository.findById(41L)).thenReturn(Optional.of(orphan));

        com.fis.core.exception.NotFoundException a = assertThrows(com.fis.core.exception.NotFoundException.class,
                () -> service.reverse(31415L, "u"));
        com.fis.core.exception.NotFoundException b = assertThrows(com.fis.core.exception.NotFoundException.class,
                () -> service.reverse(41L, "u"));

        assertEquals("Không tìm thấy phiếu cần thao tác", a.getMessage());
        assertEquals("Không tìm thấy dòng tồn kho tương ứng", b.getMessage());
    }
}
