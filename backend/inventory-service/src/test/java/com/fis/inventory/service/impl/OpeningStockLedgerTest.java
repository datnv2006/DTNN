package com.fis.inventory.service.impl;

import com.fis.inventory.entity.OpeningStock;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.model.request.StockLedgerPostRequest;
import com.fis.inventory.repository.StockInventoryRepository;
import com.fis.inventory.repository.StockMovementRepository;
import com.fis.inventory.service.StockLedgerService;
import jakarta.validation.ValidationException;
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
import java.util.Arrays;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tồn kho ban đầu của Bộ/Ngành ghi vào sổ kho chung (loại OPENING); khóa dòng tồn trước khi đọc. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OpeningStockLedgerTest {

    @Mock StockLedgerService ledger;
    @Mock StockInventoryRepository inventoryRepository;
    @Mock StockMovementRepository movementRepository;

    OpeningStockLedger openingLedger;
    StockMovement openingMovement;

    @BeforeEach
    void setUp() {
        openingLedger = new OpeningStockLedger(ledger, inventoryRepository, movementRepository, TestMessages.vi());
        when(inventoryRepository.findIdByWarehouseIdAndGoodsId(100L, 10L)).thenReturn(Optional.of(1L));
        when(inventoryRepository.findIdByWarehouseIdAndGoodsId(101L, 10L)).thenReturn(Optional.of(2L));
        openingMovement = StockMovement.builder().movementId(900L).stockInventoryId(1L).movementType("OPENING").build();
        when(movementRepository.findFirstByStockInventoryIdAndMovementTypeAndMovementStatus(1L, "OPENING", "APPROVED"))
                .thenReturn(Optional.of(openingMovement));
        when(movementRepository.existsByStockInventoryIdAndMovementTypeInAndMovementStatus(anyLong(), anyCollection(),
                anyString())).thenReturn(false);
    }

    private static OpeningStock stock(long warehouseId, String qty, String note) {
        return OpeningStock.builder().id(5L).openingDate(MinistryDates.today()).goodsId(10L).warehouseId(warehouseId)
                .qty(new BigDecimal(qty)).unitPrice(new BigDecimal("200")).note(note).build();
    }

    private void tradeExists() {
        when(movementRepository.existsByStockInventoryIdAndMovementTypeInAndMovementStatus(anyLong(), anyCollection(),
                anyString())).thenReturn(true);
    }

    @Test
    void createPostsAnInboundOpeningMovementWithLotLine() {
        openingLedger.post(stock(100L, "60", "ghi chú"));

        ArgumentCaptor<StockLedgerPostRequest> captor = ArgumentCaptor.forClass(StockLedgerPostRequest.class);
        verify(ledger).post(captor.capture());
        StockLedgerPostRequest posted = captor.getValue();
        assertEquals(StockLedgerService.OPENING, posted.getMovementType());
        assertNull(posted.getMovementId());
        assertEquals(MinistryDates.today().atStartOfDay(), posted.getMovementDate());
        assertEquals("ghi chú", posted.getDescription());
        assertEquals(0, new BigDecimal("60").compareTo(posted.getLines().get(0).getQty()));
    }

    @Test
    void changingQuantityAdjustsInPlaceSoItStillWorksAfterExports() {
        tradeExists();

        openingLedger.repost(stock(100L, "60", null), stock(100L, "80", null));

        ArgumentCaptor<StockLedgerPostRequest> captor = ArgumentCaptor.forClass(StockLedgerPostRequest.class);
        verify(ledger).adjust(captor.capture());
        assertEquals(900L, captor.getValue().getMovementId());
        assertEquals(0, new BigDecimal("80").compareTo(captor.getValue().getLines().get(0).getQty()));
        verify(ledger, never()).reverse(anyLong(), any());
    }

    @Test
    void inventoryRowsAreLockedInAscendingIdOrderBeforeAnyTradeCheck() {
        openingLedger.repost(stock(101L, "60", null), stock(100L, "60", null));

        InOrder order = Mockito.inOrder(ledger, movementRepository);
        order.verify(ledger).lockInventories(Arrays.asList(2L, 1L));
        order.verify(movementRepository).existsByStockInventoryIdAndMovementTypeInAndMovementStatus(anyLong(),
                anyCollection(), anyString());
    }

    @Test
    void changingOnlyTheNoteDoesNotTouchStockOrLots() {
        tradeExists();

        openingLedger.repost(stock(100L, "60", "cũ"), stock(100L, "60", "mới"));

        verify(ledger, never()).adjust(any());
        verify(ledger, never()).reverse(anyLong(), any());
        verify(ledger, never()).post(any());
        assertEquals("mới", openingMovement.getDescription());
        verify(movementRepository).save(openingMovement);
    }

    @Test
    void movingToAnotherWarehouseIsBlockedOnceTheOldOneHasTrades() {
        tradeExists();

        OpeningStock before = stock(100L, "60", null);
        OpeningStock after = stock(101L, "60", null);
        assertThrows(ValidationException.class, () -> openingLedger.repost(before, after));

        verify(ledger, never()).reverse(anyLong(), any());
        verify(ledger, never()).post(any());
    }

    @Test
    void movingToAnotherWarehouseWithoutTradesReversesThenPostsOntoTheSameMovement() {
        openingLedger.repost(stock(100L, "60", null), stock(101L, "60", null));

        InOrder order = Mockito.inOrder(ledger);
        order.verify(ledger).reverse(Mockito.eq(900L), any());
        order.verify(ledger).post(any());
    }

    @Test
    void rowThatWasNeverPostedIsPostedFreshOnUpdate() {
        when(movementRepository.findFirstByStockInventoryIdAndMovementTypeAndMovementStatus(1L, "OPENING", "APPROVED"))
                .thenReturn(Optional.empty());

        openingLedger.repost(stock(100L, "60", null), stock(100L, "80", null));

        verify(ledger, never()).reverse(anyLong(), any());
        verify(ledger).post(any());
    }

    @Test
    void deleteLocksThenHardDeletesTheOpeningMovement() {
        openingLedger.remove(stock(100L, "60", null));

        InOrder order = Mockito.inOrder(ledger);
        order.verify(ledger).lockInventories(Arrays.asList(1L));
        order.verify(ledger).delete(Mockito.eq(900L), any());
    }

    @Test
    void deleteIsBlockedWhenTheWarehouseGoodsAlreadyHaveImportsOrExports() {
        tradeExists();

        OpeningStock opening = stock(100L, "60", null);
        ValidationException e = assertThrows(ValidationException.class, () -> openingLedger.remove(opening));

        assertEquals("Kho đã phát sinh nhập hoặc xuất của mặt hàng này, không được đổi Kho dự trữ/Tên hàng hoặc xóa tồn kho ban đầu.",
                e.getMessage());
        verify(ledger, never()).delete(anyLong(), any());
    }
}
