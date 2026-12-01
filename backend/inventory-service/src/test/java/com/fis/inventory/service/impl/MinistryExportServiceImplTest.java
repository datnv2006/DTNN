package com.fis.inventory.service.impl;

import com.fis.core.exception.NotFoundException;
import com.fis.inventory.dto.MinistryExportDto;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.model.request.MinistryExportReq;
import com.fis.inventory.model.request.MinistryFileRequest;
import com.fis.inventory.repository.StockMovementRepository;
import com.fis.inventory.service.StockLedgerService;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MinistryExportServiceImplTest {

    private static final MinistryDirection EXPORT = MinistryDirection.EXPORT;

    @Mock StockMovementRepository movementRepository;
    @Mock StockLedgerService ledger;
    @Mock MinistryScopeHelper scope;
    @Mock MinistryMovementQuery query;
    @Mock MinistryMovementWriter writer;
    @Mock MinistryRecordValidator validator;
    @Mock MinistryExportAssembler assembler;
    @Mock MinistryAttachments attachments;
    @Mock MinistryExcelHelper excel;
    @Mock MinistryFileProcessor fileProcessor;
    @Mock org.springframework.transaction.PlatformTransactionManager transactionManager;

    MinistryExportServiceImpl service;
    StockMovement stored;

    @BeforeEach
    void setUp() {
        service = new MinistryExportServiceImpl(movementRepository, ledger, scope, query, writer, validator, assembler,
                attachments, excel, fileProcessor, transactionManager, TestMessages.vi());
        stored = StockMovement.builder().movementId(500L).movementType(StockLedgerService.EXPORT).warehouseId(100L)
                .movementStatus(StockLedgerService.STATUS_APPROVED).build();
        when(scope.loadMovement(500L, EXPORT)).thenReturn(stored);
        when(scope.loadMovementForUpdate(500L, EXPORT)).thenReturn(stored);
        when(writer.post(any(), any())).thenReturn(stored);
        when(writer.replace(any(), any(), any())).thenReturn(stored);
        when(assembler.toDtos(any())).thenReturn(List.of(MinistryExportDto.builder().movementId(500L).build()));
        when(attachments.load(any(), anyLong())).thenReturn(List.of());
    }

    private static MinistryExportReq req() {
        MinistryExportReq r = new MinistryExportReq();
        r.setMinistryCode("BQP");
        r.setMovementDate(MinistryDates.today());
        r.setMethod("XUAT_BAN");
        r.setGoodsCategoryId(1L);
        r.setGoodsId(10L);
        r.setWarehouseId(100L);
        r.setQty(new BigDecimal("80"));
        r.setUnitPrice(new BigDecimal("500"));
        r.setFiles(List.of(new MinistryFileRequest(7L, "Quyết định")));
        return r;
    }

    @Test
    void createValidatesThenPostsAndSyncsAttachments() {
        Map<Long, String> files = new LinkedHashMap<>();
        files.put(7L, "Quyết định");
        when(attachments.validate(any(), any(), any())).thenReturn(files);

        MinistryExportDto dto = service.create(req());

        assertEquals(500L, dto.getMovementId());
        InOrder order = Mockito.inOrder(validator, writer, attachments);
        order.verify(validator).validate(any(), any());
        order.verify(writer).post(any(), any());
        order.verify(attachments).sync(EXPORT, 500L, files);
    }

    @Test
    void updateKeepsTheSameMovementIdInsteadOfCancelAndRepost() {
        Map<Long, String> files = Map.of(7L, "Quyết định");
        when(attachments.validate(any(), any(), any())).thenReturn(files);

        service.update(500L, req());

        verify(validator).assertEditable(stored, EXPORT, false);
        verify(writer).replace(Mockito.eq(stored), any(), Mockito.eq(EXPORT));
        verify(writer, never()).post(any(), any());
        verify(attachments).sync(EXPORT, 500L, files);
        verify(ledger, never()).cancel(anyLong(), any());
    }

    @Test
    void updateOfLockedRecordStopsBeforeTouchingTheLedger() {
        doThrow(new ValidationException("khóa")).when(validator).assertEditable(stored, EXPORT, false);

        MinistryExportReq request = req();
        assertThrows(ValidationException.class, () -> service.update(500L, request));

        verify(writer, never()).replace(any(), any(), any());
    }

    @Test
    void deleteIsAHardDeleteOfLedgerRowAndAttachments() {
        service.delete(500L);

        verify(validator).assertEditable(stored, EXPORT, true);
        InOrder order = Mockito.inOrder(ledger, attachments);
        order.verify(ledger).delete(Mockito.eq(500L), any());
        order.verify(attachments).deleteAll(EXPORT, 500L);
        verify(ledger, never()).cancel(anyLong(), any());
    }

    @Test
    void recordOutsideMinistryScopeIsNotVisible() {
        when(scope.loadMovement(8L, EXPORT)).thenThrow(new NotFoundException("không thấy"));
        when(scope.loadMovementForUpdate(8L, EXPORT)).thenThrow(new NotFoundException("không thấy"));

        assertThrows(NotFoundException.class, () -> service.getById(8L));
        assertThrows(NotFoundException.class, () -> service.delete(8L));
        MinistryExportReq request = req();
        assertThrows(NotFoundException.class, () -> service.update(8L, request));
        verify(ledger, never()).delete(anyLong(), any());
        verify(writer, never()).replace(any(), any(), any());
    }

    @Test
    void detailCarriesAttachmentsWithContent() {
        when(attachments.load(EXPORT, 500L)).thenReturn(List.of(
                com.fis.inventory.dto.MinistryFileDto.builder().documentId(7L).fileName("a.pdf").content("Quyết định").build()));

        MinistryExportDto dto = service.getById(500L);

        assertEquals("Quyết định", dto.getFiles().get(0).getContent());
        assertEquals(7L, dto.getFiles().get(0).getDocumentId());
    }
}
