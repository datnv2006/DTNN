package com.fis.inventory.service.impl;

import com.fis.inventory.dto.MinistryImportDto;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.model.request.MinistryImportRequest;
import com.fis.inventory.repository.StockMovementRepository;
import com.fis.inventory.service.StockLedgerService;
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
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MinistryImportServiceImplTest {

    private static final MinistryDirection IMPORT = MinistryDirection.IMPORT;

    @Mock StockMovementRepository movementRepository;
    @Mock StockLedgerService ledger;
    @Mock MinistryScopeHelper scope;
    @Mock MinistryMovementQuery query;
    @Mock MinistryMovementWriter writer;
    @Mock MinistryRecordValidator validator;
    @Mock MinistryImportAssembler assembler;
    @Mock MinistryAttachments attachments;
    @Mock MinistryExcelHelper excel;
    @Mock MinistryFileProcessor fileProcessor;
    @Mock org.springframework.transaction.PlatformTransactionManager transactionManager;

    MinistryImportServiceImpl service;
    StockMovement stored;

    @BeforeEach
    void setUp() {
        service = new MinistryImportServiceImpl(movementRepository, ledger, scope, query, writer, validator, assembler,
                attachments, excel, fileProcessor, transactionManager, TestMessages.vi());
        stored = StockMovement.builder().movementId(300L).movementType(StockLedgerService.IMPORT).warehouseId(100L)
                .movementStatus(StockLedgerService.STATUS_APPROVED).build();
        when(scope.loadMovement(300L, IMPORT)).thenReturn(stored);
        when(scope.loadMovementForUpdate(300L, IMPORT)).thenReturn(stored);
        when(writer.replace(any(), any(), any())).thenReturn(stored);
        when(assembler.toDtos(any())).thenReturn(List.of(MinistryImportDto.builder().id(300L).build()));
        when(attachments.validate(any(), any(), any())).thenReturn(Map.of());
        when(attachments.load(any(), anyLong())).thenReturn(List.of());
    }

    private static MinistryImportRequest req() {
        return MinistryImportRequest.builder().ministryCode("BQP").importDate(MinistryDates.today()).method("NHAP_MUA")
                .goodsCategoryId(1L).goodsId(10L).qty(BigDecimal.TEN).unitPrice(BigDecimal.ONE).warehouseId(100L).build();
    }

    @Test
    void updateKeepsTheSameMovementId() {
        MinistryImportDto dto = service.update(300L, req());

        assertEquals(300L, dto.getId());
        verify(validator).assertEditable(stored, IMPORT, false);
        verify(writer).replace(Mockito.eq(stored), any(), Mockito.eq(IMPORT));
        verify(writer, never()).post(any(), any());
        verify(attachments).sync(IMPORT, 300L, Map.of());
        verify(attachments).validate(any(), Mockito.eq(IMPORT), Mockito.eq(300L));
    }

    @Test
    void deleteIsAHardDeleteOfLedgerRowAndAttachments() {
        service.delete(300L);

        verify(validator).assertEditable(stored, IMPORT, true);
        InOrder order = Mockito.inOrder(ledger, attachments);
        order.verify(ledger).delete(Mockito.eq(300L), any());
        order.verify(attachments).deleteAll(IMPORT, 300L);
        verify(ledger, never()).cancel(anyLong(), any());
    }
}
