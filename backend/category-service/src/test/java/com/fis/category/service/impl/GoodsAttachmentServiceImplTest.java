package com.fis.category.service.impl;

import com.fis.category.entity.DocumentFile;
import com.fis.category.entity.DocumentLink;
import com.fis.category.repository.DocumentFileRepository;
import com.fis.category.repository.DocumentLinkRepository;
import com.fis.category.repository.DocumentRepository;
import com.fis.category.repository.GoodsRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoodsAttachmentServiceImplTest {
    @Mock GoodsRepository goodsRepository;
    @Mock DocumentRepository documentRepository;
    @Mock DocumentFileRepository documentFileRepository;
    @Mock DocumentLinkRepository documentLinkRepository;
    @Mock FileStorageManager fileStorageManager;
    @Mock FileStorageService storage;
    @Mock MessageHelper messageHelper;

    private GoodsAttachmentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new GoodsAttachmentServiceImpl(
                goodsRepository,
                documentRepository,
                documentFileRepository,
                documentLinkRepository,
                fileStorageManager,
                messageHelper);
        lenient().when(messageHelper.getMessage(any(String.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void download_readsFileLinkedToGoods() {
        DocumentLink link = DocumentLink.builder()
                .documentId(100L)
                .objectType("GOODS")
                .linkRole("ATTACHMENT")
                .build();
        DocumentFile file = DocumentFile.builder()
                .documentId(100L)
                .fileName("manual.pdf")
                .filePath("documents/goods/1/manual.pdf")
                .build();
        when(documentLinkRepository.findByDocumentId(100L)).thenReturn(List.of(link));
        when(documentFileRepository.findByDocumentId(100L)).thenReturn(List.of(file));
        when(fileStorageManager.getDefault()).thenReturn(storage);
        when(storage.get(null, file.getFilePath(), null)).thenReturn(new byte[]{1, 2, 3});

        var result = service.download(100L);

        assertThat(result.fileName()).isEqualTo("manual.pdf");
        assertThat(result.contentType()).isEqualTo("application/pdf");
        assertThat(result.content()).containsExactly(1, 2, 3);
    }

    @Test
    void download_rejectsFileNotLinkedToGoods() {
        DocumentLink link = DocumentLink.builder()
                .documentId(100L)
                .objectType("WAREHOUSE")
                .linkRole("ATTACHMENT")
                .build();
        when(documentLinkRepository.findByDocumentId(100L)).thenReturn(List.of(link));

        assertThatThrownBy(() -> service.download(100L))
                .isInstanceOf(ValidationException.class)
                .hasMessage("goods.message.validation.attachmentInvalidLink");

        verify(documentFileRepository, never()).findByDocumentId(100L);
        verify(fileStorageManager, never()).getDefault();
    }

    @Test
    void upload_rejectsUnknownGoodsWithExistingMessageKey() {
        when(goodsRepository.existsById(99L)).thenReturn(false);

        assertThatThrownBy(() -> service.uploadAttachments(99L, "content", List.of()))
                .isInstanceOf(ValidationException.class)
                .hasMessage("goods.message.notFound");
    }

    @Test
    void upload_rejectsEmptyFileListWithExistingMessageKey() {
        when(goodsRepository.existsById(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.uploadAttachments(1L, "content", List.of()))
                .isInstanceOf(ValidationException.class)
                .hasMessage("goods.message.validation.attachmentFileRequired");
    }
}
