package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.entity.Document;
import com.fis.inventory.entity.DocumentFile;
import com.fis.inventory.entity.DocumentLink;
import com.fis.inventory.repository.DocumentFileRepository;
import com.fis.inventory.repository.DocumentLinkRepository;
import com.fis.inventory.repository.DocumentRepository;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** File scan "Gửi duyệt bên ngoài" phải: tồn tại, của chính người gửi, có tệp, chưa gắn hồ sơ khác. */
class PreservationExternalScanValidatorTest {

    private DocumentRepository documentRepository;
    private DocumentFileRepository fileRepository;
    private DocumentLinkRepository linkRepository;
    private PreservationExternalScanValidator validator;

    @BeforeEach
    void setUp() {
        documentRepository = mock(DocumentRepository.class);
        fileRepository = mock(DocumentFileRepository.class);
        linkRepository = mock(DocumentLinkRepository.class);
        validator = new PreservationExternalScanValidator(documentRepository, fileRepository, linkRepository,
                mock(MessageHelper.class));
    }

    private void document(Long id, String createdBy, String filePath, DocumentLink... links) {
        Document document = new Document();
        document.setDocumentId(id);
        document.setCreatedBy(createdBy);
        when(documentRepository.findById(id)).thenReturn(Optional.of(document));
        DocumentFile file = new DocumentFile();
        file.setFilePath(filePath);
        when(fileRepository.findByDocumentId(id)).thenReturn(List.of(file));
        when(linkRepository.findByDocumentIdIn(List.of(id))).thenReturn(List.of(links));
    }

    private static DocumentLink link(String objectType, Long objectId) {
        DocumentLink link = new DocumentLink();
        link.setObjectType(objectType);
        link.setObjectId(objectId);
        return link;
    }

    private void asUser(Runnable action) {
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("canbo01");
            action.run();
        }
    }

    @Test
    @DisplayName("Tệp của chính người gửi, có file, chưa gắn đâu (hoặc đã gắn đúng sổ này): hợp lệ")
    void ownUnlinkedFile_ok() {
        document(11L, "canbo01", "quality/documents/scan.pdf");
        document(12L, "canbo01", "quality/documents/scan2.pdf", link("PRESERVATION_BOOK", 7L));

        asUser(() -> assertThatCode(() -> validator.requireUsable(7L, List.of(11L, 12L))).doesNotThrowAnyException());
    }

    @Test
    @DisplayName("Tài liệu của người khác / không tồn tại / không có tệp / đã gắn hồ sơ khác: chặn")
    void unusableFiles_rejected() {
        document(21L, "nguoikhac", "a.pdf");
        document(22L, "canbo01", " ");
        document(23L, "canbo01", "b.pdf", link("DOC_HEADER", 500L));
        when(documentRepository.findById(24L)).thenReturn(Optional.empty());

        asUser(() -> {
            for (Long id : List.of(21L, 22L, 23L, 24L)) {
                List<Long> ids = List.of(id);
                assertThatThrownBy(() -> validator.requireUsable(7L, ids)).isInstanceOf(ValidationException.class);
            }
        });
    }
}
