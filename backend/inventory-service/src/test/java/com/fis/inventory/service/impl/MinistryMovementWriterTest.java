package com.fis.inventory.service.impl;

import com.fis.inventory.entity.StockInventory;
import com.fis.inventory.entity.StockInventoryDetail;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.model.request.StockLedgerPostRequest;
import com.fis.inventory.model.response.MinistryValidationException;
import com.fis.inventory.repository.MinistryExportLotRepository;
import com.fis.inventory.repository.StockInventoryRepository;
import com.fis.inventory.service.StockLedgerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MinistryMovementWriterTest {

    @Mock StockLedgerService ledger;
    @Mock StockInventoryRepository inventoryRepository;
    @Mock MinistryExportLotRepository lotRepository;

    MinistryMovementWriter writer;

    @BeforeEach
    void setUp() {
        writer = new MinistryMovementWriter(ledger, inventoryRepository, lotRepository, TestMessages.vi());
        // Tồn thực hiện 100 = tồn đầu 60 (lô 11, ghi sổ loại OPENING) + nhập 40 (lô 12).
        StockInventory inv = new StockInventory();
        inv.setStockInventoryId(1L);
        inv.setTotalQty(new BigDecimal("100"));
        when(inventoryRepository.lockByWarehouseIdAndGoodsId(100L, 10L)).thenReturn(Optional.of(inv));
        when(lotRepository.findByStockInventoryIdAndQtyGreaterThanOrderByCreatedAtAscStockInventoryDetailIdAsc(
                1L, BigDecimal.ZERO)).thenReturn(List.of(lot(11L, "60"), lot(12L, "40")));
        when(ledger.post(any())).thenReturn(StockMovement.builder().movementId(500L).build());
    }

    private static StockInventoryDetail lot(long id, String qty) {
        StockInventoryDetail d = new StockInventoryDetail();
        d.setStockInventoryDetailId(id);
        d.setQty(new BigDecimal(qty));
        return d;
    }

    private static MinistryRecord recordOf(String qty) {
        return new MinistryRecord("BQP", MinistryDates.today(), "XUAT_BAN", 1L, 10L, new BigDecimal(qty),
                new BigDecimal("500"), 100L, "  ghi chu  ");
    }

    @Test
    void exportDeductsLotsFifoAtExportUnitPrice() {
        writer.post(recordOf("80"), MinistryDirection.EXPORT);

        ArgumentCaptor<StockLedgerPostRequest> captor = ArgumentCaptor.forClass(StockLedgerPostRequest.class);
        verify(ledger).post(captor.capture());
        StockLedgerPostRequest posted = captor.getValue();
        assertEquals(StockLedgerService.EXPORT, posted.getMovementType());
        assertEquals("ghi chu", posted.getDescription());
        assertEquals(2, posted.getLines().size());
        assertEquals(0, new BigDecimal("60").compareTo(posted.getLines().get(0).getQty()));
        assertEquals(0, new BigDecimal("20").compareTo(posted.getLines().get(1).getQty()));
        posted.getLines().forEach(l -> assertEquals(0, new BigDecimal("500").compareTo(l.getUnitPrice())));
    }

    @Test
    void openingStockCountsTowardsTheStockCheckSoExactlyOnHandIsAllowed() {
        writer.post(recordOf("100"), MinistryDirection.EXPORT);
        verify(ledger).post(any());
    }

    @Test
    void exportAboveOnHandIsBlockedWithExactMessageOnQtyField() {
        MinistryRecord rec = recordOf("100.5");
        MinistryValidationException e = assertThrows(MinistryValidationException.class,
                () -> writer.post(rec, MinistryDirection.EXPORT));
        assertEquals("Số lượng xuất (100.5) vượt quá tồn kho thực hiện hiện có tại kho đã chọn (100).", e.getMessage());
        assertEquals("qty", e.getErrors().get(0).getField());
        assertEquals("EXCEEDS_AVAILABLE_QUANTITY", e.getErrors().get(0).getCode());
        verify(ledger, never()).post(any());
    }

    @Test
    void noInventoryRowBlocksExport() {
        when(inventoryRepository.lockByWarehouseIdAndGoodsId(100L, 10L)).thenReturn(Optional.empty());
        MinistryRecord rec = recordOf("1");
        MinistryValidationException e = assertThrows(MinistryValidationException.class,
                () -> writer.post(rec, MinistryDirection.EXPORT));
        assertEquals("Số lượng xuất (1) vượt quá tồn kho thực hiện hiện có tại kho đã chọn (0).", e.getMessage());
    }

    @Test
    void importPostsOneLotLineAtImportPriceWithoutStockCheck() {
        MinistryRecord r = new MinistryRecord("BQP", MinistryDates.today(), "NHAP_MUA", 1L, 10L, new BigDecimal("7"),
                new BigDecimal("300"), 100L, null);
        writer.post(r, MinistryDirection.IMPORT);

        ArgumentCaptor<StockLedgerPostRequest> captor = ArgumentCaptor.forClass(StockLedgerPostRequest.class);
        verify(ledger).post(captor.capture());
        StockLedgerPostRequest posted = captor.getValue();
        assertEquals(StockLedgerService.IMPORT, posted.getMovementType());
        assertNull(posted.getMovementId());
        assertNull(posted.getDescription());
        assertEquals(1, posted.getLines().size());
        assertNull(posted.getLines().get(0).getStockInventoryDetailId());
        verify(inventoryRepository, never()).lockByWarehouseIdAndGoodsId(any(), any());
    }

    @Test
    void importEditOnSameWarehouseAndGoodsAdjustsInPlaceInsteadOfReverseAndRepost() {
        StockMovement old = StockMovement.builder().movementId(77L).stockInventoryId(1L).warehouseId(100L).goodsId(10L).build();
        when(inventoryRepository.findIdByWarehouseIdAndGoodsId(100L, 10L)).thenReturn(Optional.of(1L));
        MinistryRecord r = new MinistryRecord("BQP", MinistryDates.today(), "NHAP_MUA", 1L, 10L, new BigDecimal("7"),
                new BigDecimal("300"), 100L, null);

        writer.replace(old, r, MinistryDirection.IMPORT);

        ArgumentCaptor<StockLedgerPostRequest> captor = ArgumentCaptor.forClass(StockLedgerPostRequest.class);
        verify(ledger).adjust(captor.capture());
        assertEquals(77L, captor.getValue().getMovementId());
        verify(ledger, never()).reverse(Mockito.anyLong(), any());
        verify(ledger, never()).post(any());
    }

    @Test
    void importEditThatChangesWarehouseReversesThenPosts() {
        StockMovement old = StockMovement.builder().movementId(77L).stockInventoryId(1L).warehouseId(555L).goodsId(10L).build();
        when(inventoryRepository.findIdByWarehouseIdAndGoodsId(100L, 10L)).thenReturn(Optional.of(2L));
        MinistryRecord r = new MinistryRecord("BQP", MinistryDates.today(), "NHAP_MUA", 1L, 10L, new BigDecimal("7"),
                new BigDecimal("300"), 100L, null);

        writer.replace(old, r, MinistryDirection.IMPORT);

        InOrder order = Mockito.inOrder(ledger);
        order.verify(ledger).lockInventories(java.util.Arrays.asList(1L, 2L));
        order.verify(ledger).reverse(Mockito.eq(77L), any());
        order.verify(ledger).post(any());
        verify(ledger, never()).adjust(any());
    }

    @Test
    void replaceReversesOldEffectThenPostsOntoTheSameMovementId() {
        StockMovement old = StockMovement.builder().movementId(321L).stockInventoryId(1L).warehouseId(100L).goodsId(10L).build();
        when(inventoryRepository.findIdByWarehouseIdAndGoodsId(100L, 10L)).thenReturn(Optional.of(1L));

        writer.replace(old, recordOf("30"), MinistryDirection.EXPORT);

        InOrder order = Mockito.inOrder(ledger);
        order.verify(ledger).lockInventories(any());
        order.verify(ledger).reverse(Mockito.eq(321L), any());
        ArgumentCaptor<StockLedgerPostRequest> captor = ArgumentCaptor.forClass(StockLedgerPostRequest.class);
        order.verify(ledger).post(captor.capture());
        assertEquals(321L, captor.getValue().getMovementId());
    }

    @Test
    void exportCheckUsesTotalMinusHoldQuantity() {
        StockInventory inv = new StockInventory();
        inv.setStockInventoryId(1L);
        inv.setTotalQty(new BigDecimal("100"));
        inv.setHoldQty(new BigDecimal("40"));
        when(inventoryRepository.lockByWarehouseIdAndGoodsId(100L, 10L)).thenReturn(Optional.of(inv));

        MinistryRecord rec = recordOf("61");
        MinistryValidationException e = assertThrows(MinistryValidationException.class,
                () -> writer.post(rec, MinistryDirection.EXPORT));

        assertEquals("Số lượng xuất (61) vượt quá tồn kho thực hiện hiện có tại kho đã chọn (60).", e.getMessage());
        writer.post(recordOf("60"), MinistryDirection.EXPORT);
    }

    @Test
    void ministryScreenRecordsNeverCarryVoucherOrderOrDecision() {
        writer.post(recordOf("10"), MinistryDirection.EXPORT);
        writer.post(new MinistryRecord("BQP", MinistryDates.today(), "NHAP_MUA", 1L, 10L, BigDecimal.TEN, BigDecimal.ONE,
                100L, null), MinistryDirection.IMPORT);

        ArgumentCaptor<StockLedgerPostRequest> captor = ArgumentCaptor.forClass(StockLedgerPostRequest.class);
        verify(ledger, times(2)).post(captor.capture());
        captor.getAllValues().forEach(p -> {
            assertNull(p.getVoucherId());
            assertNull(p.getOrderId());
            assertNull(p.getDecisionId());
        });
    }
}
