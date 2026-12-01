package com.fis.category.service.impl;

import com.fis.category.entity.Document;
import com.fis.category.entity.DocumentFile;
import com.fis.category.entity.DocumentLink;
import com.fis.category.repository.DocumentFileRepository;
import com.fis.category.repository.DocumentLinkRepository;
import com.fis.category.repository.DocumentRepository;
import com.fis.category.repository.WarehouseRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WarehouseAttachmentServiceImplTest {
    @Mock WarehouseRepository warehouseRepository;
    @Mock DocumentRepository documentRepository;
    @Mock DocumentFileRepository documentFileRepository;
    @Mock DocumentLinkRepository documentLinkRepository;
    @Mock FileStorageManager fileStorageManager;
    @Mock FileStorageService storage;
    @Mock MessageHelper messageHelper;

    private WarehouseAttachmentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new WarehouseAttachmentServiceImpl(
                warehouseRepository,
                documentRepository,
                documentFileRepository,
                documentLinkRepository,
                fileStorageManager,
                messageHelper);
        lenient().when(messageHelper.getMessage(any(String.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void uploadTest_savesDocumentFileAndWarehouseLink() {
        MockMultipartFile file = new MockMultipartFile("files", "note.txt", "text/plain", "abc".getBytes());
        when(messageHelper.getMessage("warehouse.attachment.document.name", 43L))
                .thenReturn("File đính kèm kho 43");
        when(warehouseRepository.existsById(43L)).thenReturn(true);
        when(documentRepository.save(any(Document.class))).thenAnswer(invocation -> {
            Document document = invocation.getArgument(0);
            document.setDocumentId(100L);
            return document;
        });
        when(fileStorageManager.getDefault()).thenReturn(storage);
        when(storage.putAutoStream(any(), any(), any(), any(), anyLong(), any()))
                .thenReturn(StoredObject.builder().bucket("business").fullKey("documents/note.txt")
                        .contentType("text/plain").size(3L).build());
        when(documentFileRepository.save(any(DocumentFile.class))).thenAnswer(invocation -> {
            DocumentFile documentFile = invocation.getArgument(0);
            documentFile.setFileId(200L);
            return documentFile;
        });

        var result = service.upload(43L, List.of(file));

        assertThat(result).singleElement().satisfies(saved -> {
            assertThat(saved.getId()).isEqualTo(200L);
            assertThat(saved.getWarehouseId()).isEqualTo(43L);
            assertThat(saved.getFileName()).isEqualTo("note.txt");
            assertThat(saved.getContentType()).isEqualTo("text/plain");
        });
        ArgumentCaptor<DocumentLink> linkCaptor = ArgumentCaptor.forClass(DocumentLink.class);
        verify(documentLinkRepository).save(linkCaptor.capture());
        assertThat(linkCaptor.getValue().getObjectType()).isEqualTo("WAREHOUSE");
        assertThat(linkCaptor.getValue().getObjectId()).isEqualTo(43L);
        assertThat(linkCaptor.getValue().getDocumentId()).isEqualTo(100L);
        assertThat(linkCaptor.getValue().getLinkRole()).isEqualTo("ATTACHMENT");
    }

    @Test
    void uploadTest_rejectsUnknownWarehouse() {
        when(warehouseRepository.existsById(99L)).thenReturn(false);

        MultipartFile file = new MockMultipartFile("files", "note.txt", "text/plain", "abc".getBytes());
        List<MultipartFile> files = List.of(file);
        assertThatThrownBy(() -> service.upload(99L, files))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.notFound");
        verify(documentRepository, never()).save(any());
    }

    @Test
    void listTest_returnsOnlyWarehouseAttachmentFiles() {
        DocumentLink attachmentLink = DocumentLink.builder().documentId(100L).objectType("WAREHOUSE")
                .objectId(43L).linkRole("ATTACHMENT").build();
        DocumentLink otherRole = DocumentLink.builder().documentId(101L).objectType("WAREHOUSE")
                .objectId(43L).linkRole("APPROVAL").build();
        DocumentFile file = DocumentFile.builder().fileId(200L).documentId(100L).fileName("note.txt")
                .filePath("documents/note.txt").fileSize(3L).uploadedAt(LocalDateTime.now()).build();
        when(documentLinkRepository.findByObjectTypeAndObjectId("WAREHOUSE", 43L))
                .thenReturn(List.of(attachmentLink, otherRole));
        when(documentFileRepository.findByDocumentId(100L)).thenReturn(List.of(file));

        var result = service.list(43L);

        assertThat(result).singleElement().satisfies(saved -> {
            assertThat(saved.getId()).isEqualTo(200L);
            assertThat(saved.getWarehouseId()).isEqualTo(43L);
            assertThat(saved.getFileName()).isEqualTo("note.txt");
        });
        verify(documentFileRepository, never()).findByDocumentId(101L);
    }

    @Test
    void downloadTest_readsDocumentFileFromStorage() {
        DocumentFile file = DocumentFile.builder().fileId(200L).documentId(100L)
                .fileName("note.txt").filePath("documents/note.txt").build();
        DocumentLink link = DocumentLink.builder().documentId(100L).objectType("WAREHOUSE")
                .objectId(43L).linkRole("ATTACHMENT").build();
        when(documentFileRepository.findById(200L)).thenReturn(Optional.of(file));
        when(documentLinkRepository.findByDocumentId(100L)).thenReturn(List.of(link));
        when(fileStorageManager.getDefault()).thenReturn(storage);
        when(storage.get(null, "documents/note.txt", null)).thenReturn("abc".getBytes());

        var result = service.download(200L);

        assertThat(result.fileName()).isEqualTo("note.txt");
        assertThat(result.contentType()).isEqualTo("text/plain");
        assertThat(result.content()).isEqualTo("abc".getBytes());
    }

    @Test
    void downloadTest_rejectsFileNotLinkedToWarehouse() {
        DocumentFile file = DocumentFile.builder().fileId(200L).documentId(100L).build();
        DocumentLink link = DocumentLink.builder().documentId(100L).objectType("PLAN")
                .objectId(43L).linkRole("ATTACHMENT").build();
        when(documentFileRepository.findById(200L)).thenReturn(Optional.of(file));
        when(documentLinkRepository.findByDocumentId(100L)).thenReturn(List.of(link));

        assertThatThrownBy(() -> service.download(200L))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.attachment.invalidLink");
        verify(fileStorageManager, never()).getDefault();
    }

    @Test
    void deleteTest_removesLastFileLinkAndDocument() {
        DocumentFile file = DocumentFile.builder().fileId(200L).documentId(100L)
                .fileName("note.txt").filePath("documents/note.txt").build();
        DocumentLink link = DocumentLink.builder().linkId(300L).documentId(100L).objectType("WAREHOUSE")
                .objectId(43L).linkRole("ATTACHMENT").build();
        when(documentFileRepository.findById(200L)).thenReturn(Optional.of(file));
        when(documentLinkRepository.findByDocumentId(100L)).thenReturn(List.of(link));
        when(documentFileRepository.findByDocumentId(100L)).thenReturn(List.of(file));
        when(fileStorageManager.getDefault()).thenReturn(storage);

        service.delete(200L);

        verify(storage).delete(null, "documents/note.txt", null);
        verify(documentFileRepository).delete(file);
        verify(documentLinkRepository).deleteAll(List.of(link));
        verify(documentRepository).deleteById(100L);
    }

    // ===================== US5 — Sơ đồ kho (spec 004) =====================

    private static final byte[] PDF_BYTES = "%PDF-1.4 so do".getBytes();
    private final DocumentLink attachmentLink = DocumentLink.builder().linkId(301L).documentId(100L)
            .objectType("WAREHOUSE").objectId(43L).linkRole("ATTACHMENT").build();
    private final DocumentLink layoutLink = DocumentLink.builder().linkId(302L).documentId(90L)
            .objectType("WAREHOUSE").objectId(43L).linkRole("LAYOUT").build();
    private final DocumentFile oldLayout = DocumentFile.builder().fileId(190L).documentId(90L)
            .fileName("a.png").filePath("old/a.png").build();

    private void stubWarehouse(String level) {
        when(warehouseRepository.findById(43L)).thenReturn(Optional.of(
                com.fis.category.entity.Warehouse.builder().id(43L).whLevel(level).status(1).build()));
    }

    /** Giả lập lưu tài liệu mới: document 110, file 210. */
    private void stubStoreNewFile() {
        when(documentRepository.save(any(Document.class))).thenAnswer(invocation -> {
            Document document = invocation.getArgument(0);
            document.setDocumentId(110L);
            return document;
        });
        when(fileStorageManager.getDefault()).thenReturn(storage);
        when(storage.putAutoStream(any(), any(), any(), any(), anyLong(), any()))
                .thenReturn(StoredObject.builder().bucket("business").fullKey("new/so-do.pdf")
                        .contentType("application/pdf").size(14L).build());
        when(documentFileRepository.save(any(DocumentFile.class))).thenAnswer(invocation -> {
            DocumentFile documentFile = invocation.getArgument(0);
            documentFile.setFileId(210L);
            return documentFile;
        });
    }

    private void stubExistingLayout() {
        when(documentLinkRepository.findByObjectTypeAndObjectId("WAREHOUSE", 43L))
                .thenReturn(List.of(attachmentLink, layoutLink));
        lenient().when(documentFileRepository.findByDocumentId(90L)).thenReturn(List.of(oldLayout));
        lenient().when(documentLinkRepository.findByDocumentId(90L)).thenReturn(List.of(layoutLink));
    }

    @Test
    void replaceLayout_firstTime_createsLayoutLink() {
        stubWarehouse("BUILDING");
        stubStoreNewFile();
        when(documentLinkRepository.findByObjectTypeAndObjectId("WAREHOUSE", 43L)).thenReturn(List.of(attachmentLink));
        MockMultipartFile file = new MockMultipartFile("file", "so-do.pdf", "application/pdf", PDF_BYTES);

        var result = service.replaceLayout(43L, file);

        assertThat(result.getFileName()).isEqualTo("so-do.pdf");
        ArgumentCaptor<DocumentLink> linkCaptor = ArgumentCaptor.forClass(DocumentLink.class);
        verify(documentLinkRepository).save(linkCaptor.capture());
        assertThat(linkCaptor.getValue().getLinkRole()).isEqualTo("LAYOUT");
        verify(storage, never()).delete(any(), any(), any());
    }

    @Test
    void replaceLayout_secondTime_removesOldLayoutKeepsAttachments() {
        stubWarehouse("BUILDING");
        stubStoreNewFile();
        stubExistingLayout();
        MockMultipartFile file = new MockMultipartFile("file", "so-do.pdf", "application/pdf", PDF_BYTES);

        service.replaceLayout(43L, file);

        verify(storage).delete(null, "old/a.png", null);
        verify(documentFileRepository).delete(oldLayout);
        verify(documentLinkRepository).deleteAll(List.of(layoutLink));
        verify(documentFileRepository, never()).findByDocumentId(100L);
    }

    @Test
    void deleteLayout_removesLayoutOnly() {
        when(fileStorageManager.getDefault()).thenReturn(storage);
        stubExistingLayout();

        service.deleteLayout(43L);

        verify(storage).delete(null, "old/a.png", null);
        verify(documentRepository).deleteById(90L);
        verify(documentFileRepository, never()).findByDocumentId(100L);
    }

    @Test
    void getLayout_returnsLayoutFileOrNull() {
        stubExistingLayout();

        assertThat(service.getLayout(43L).getFileName()).isEqualTo("a.png");

        when(documentLinkRepository.findByObjectTypeAndObjectId("WAREHOUSE", 44L)).thenReturn(List.of());
        assertThat(service.getLayout(44L)).isNull();
    }

    @Test
    void replaceLayout_invalidFile_rejectedBeforeStoring() {
        stubWarehouse("BUILDING");
        byte[] tooLarge = new byte[25 * 1024 * 1024];
        System.arraycopy(PDF_BYTES, 0, tooLarge, 0, PDF_BYTES.length);
        List<MockMultipartFile> invalidFiles = List.of(
                new MockMultipartFile("file", "so-do.docx", "application/octet-stream", "PK..".getBytes()),
                new MockMultipartFile("file", "so-do.pdf", "application/pdf", "MZ virus".getBytes()),
                new MockMultipartFile("file", "so-do.pdf", "application/pdf", tooLarge));

        for (MockMultipartFile file : invalidFiles) {
            assertThatThrownBy(() -> service.replaceLayout(43L, file))
                    .isInstanceOf(ValidationException.class)
                    .hasMessage("warehouse.layout.invalidFile");
        }
        verify(documentRepository, never()).save(any());
    }

    @Test
    void replaceLayout_notBuilding_rejected() {
        stubWarehouse("COMPARTMENT");
        MockMultipartFile file = new MockMultipartFile("file", "so-do.pdf", "application/pdf", PDF_BYTES);

        assertThatThrownBy(() -> service.replaceLayout(43L, file))
                .isInstanceOf(ValidationException.class)
                .hasMessage("warehouse.layout.levelNotSupported");
        verify(documentRepository, never()).save(any());
    }

    @Test
    void replaceLayout_storeFails_keepsOldLayout() {
        stubWarehouse("BUILDING");
        when(documentLinkRepository.findByObjectTypeAndObjectId("WAREHOUSE", 43L))
                .thenReturn(List.of(attachmentLink, layoutLink));
        when(documentRepository.save(any(Document.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(fileStorageManager.getDefault()).thenReturn(storage);
        when(storage.putAutoStream(any(), any(), any(), any(), anyLong(), any()))
                .thenThrow(new IllegalStateException("storage down"));
        MockMultipartFile file = new MockMultipartFile("file", "so-do.pdf", "application/pdf", PDF_BYTES);

        assertThatThrownBy(() -> service.replaceLayout(43L, file)).isInstanceOf(IllegalStateException.class);
        verify(storage, never()).delete(null, "old/a.png", null);
        verify(documentFileRepository, never()).delete(any(DocumentFile.class));
    }

    @Test
    void list_excludesLayoutFile() {
        when(documentLinkRepository.findByObjectTypeAndObjectId("WAREHOUSE", 43L))
                .thenReturn(List.of(attachmentLink, layoutLink));
        when(documentFileRepository.findByDocumentId(100L)).thenReturn(List.of(DocumentFile.builder()
                .fileId(200L).documentId(100L).fileName("note.txt").build()));

        assertThat(service.list(43L)).extracting(dto -> dto.getFileName()).containsExactly("note.txt");
        verify(documentFileRepository, never()).findByDocumentId(90L);
    }

    @Test
    void download_acceptsLayoutFile() {
        when(documentFileRepository.findById(190L)).thenReturn(Optional.of(oldLayout));
        when(documentLinkRepository.findByDocumentId(90L)).thenReturn(List.of(layoutLink));
        when(fileStorageManager.getDefault()).thenReturn(storage);
        when(storage.get(null, "old/a.png", null)).thenReturn(new byte[] {1});

        assertThat(service.download(190L).fileName()).isEqualTo("a.png");
    }
}
