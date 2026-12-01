package com.fis.inventory.service.impl;

import com.fis.inventory.model.response.MinistryValidationException;
import com.fis.inventory.model.request.MinistryFileRequest;
import com.fis.inventory.entity.DocumentLink;
import com.fis.inventory.repository.DocumentFileRepository;
import com.fis.inventory.repository.DocumentLinkRepository;
import com.fis.inventory.repository.DocumentRepository;
import com.fis.inventory.service.DocumentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** File đính kèm: MinIO/document chỉ bị xóa SAU KHI giao dịch commit; Nội dung ≤ 500 ký tự. */
class MinistryAttachmentsTest {

    private DocumentService documentService;
    private DocumentLinkRepository linkRepository;
    private MinistryAttachments attachments;

    @BeforeEach
    void setUp() {
        documentService = mock(DocumentService.class);
        linkRepository = mock(DocumentLinkRepository.class);
        attachments = new MinistryAttachments(documentService, mock(DocumentRepository.class),
                mock(DocumentFileRepository.class), linkRepository, TestMessages.vi(),
                mock(PlatformTransactionManager.class));
        DocumentLink link = DocumentLink.builder().documentId(7L).build();
        when(linkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc("MINISTRY_IMPORT", 1L, "ATTACHMENT"))
                .thenReturn(List.of(link));
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void hardDeleteUnlinksNowButDeletesDocumentAndStorageOnlyAfterCommit() {
        attachments.deleteAll(MinistryDirection.IMPORT, 1L);

        verify(linkRepository).deleteByDocumentIdAndObjectTypeAndObjectId(7L, "MINISTRY_IMPORT", 1L);
        verify(linkRepository, never()).deleteByDocumentId(7L);
        verify(documentService, never()).deleteDocument(7L);

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);

        verify(documentService).deleteDocument(7L);
    }

    @Test
    void rollbackNeverDeletesTheDocument() {
        attachments.sync(MinistryDirection.IMPORT, 1L, Map.of());

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verify(documentService, never()).deleteDocument(7L);
    }

    @Test
    void contentLongerThan500CharactersIsRejected() {
        List<MinistryFileRequest> files = List.of(new MinistryFileRequest(7L, "x".repeat(501)));
        MinistryValidationException e = assertThrows(MinistryValidationException.class,
                () -> attachments.validate(files, MinistryDirection.IMPORT, null));
        assertEquals("files", e.getErrors().get(0).getField());
        assertEquals("Nội dung file đính kèm không được vượt quá 500 ký tự.", e.getMessage());
    }

    @Test
    void documentStillLinkedToAnotherRecordIsNotPurged() {
        when(linkRepository.findByDocumentIdIn(List.of(7L))).thenReturn(List.of(DocumentLink.builder().documentId(7L).build()));

        attachments.deleteAll(MinistryDirection.IMPORT, 1L);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);

        verify(documentService, never()).deleteDocument(7L);
    }
}
