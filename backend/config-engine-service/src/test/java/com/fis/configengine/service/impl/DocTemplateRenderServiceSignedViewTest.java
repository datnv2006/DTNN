package com.fis.configengine.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocRenderedFileDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocSignature;
import com.fis.configengine.entity.Document;
import com.fis.configengine.entity.DocumentFile;
import com.fis.configengine.entity.DocumentLink;
import com.fis.configengine.repository.DocumentRepository;
import com.fis.configengine.repository.DocSignatureRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocumentFileRepository;
import com.fis.configengine.repository.DocumentLinkRepository;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * "Xem văn bản" chứng từ đã trình ký trong hệ thống trả bản ký số ở CURRENT_FILE_KEY (ApprovalEngine ký chồng từng cấp)
 * — như báo cáo. Trước 10/10 trả bản sinh lại từ mẫu, không có dấu ký số.
 */
@ExtendWith(MockitoExtension.class)
class DocTemplateRenderServiceSignedViewTest {

    private static final String SIGNED_KEY = "import/generated-docs/2026/10/09/lnk_x-signed-20261009223208-2e13bdd7.pdf";
    private static final byte[] SIGNED_PDF = {1, 2, 3};

    @Mock private DocHeaderRepository docHeaderRepository;
    @Mock private DocumentLinkRepository documentLinkRepository;
    @Mock private DocumentFileRepository documentFileRepository;
    @Mock private DocumentRepository documentRepository;
    @Mock private DocSignatureRepository docSignatureRepository;
    @Mock private FileStorageManager fileStorageManager;
    @Mock private FileStorageService storage;

    @InjectMocks private DocTemplateRenderServiceImpl service;

    @BeforeEach
    void storage() {
        lenient().when(fileStorageManager.getDefault()).thenReturn(storage);
        lenient().when(documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(anyString(), anyLong(), anyString()))
                .thenReturn(List.of());
    }

    private DocHeader header(String status, String mode, String key) {
        DocHeader h = new DocHeader();
        h.setDocHeaderId(540L);
        h.setApprovalStatus(status);
        h.setSignSubmitMode(mode);
        h.setCurrentFileKey(key);
        lenient().when(docHeaderRepository.findActiveById(540L)).thenReturn(Optional.of(h));
        return h;
    }

    @Test
    void signaturePositionUsesTheActualSignerSnapshotAndRetainsExistingNameMappings() {
        var signature = DocSignature.builder().signRole("BRANCH_LEADER")
                .signerName("Nguyễn Văn A").position("Phó Chi cục trưởng").build();
        var field = new com.fis.configengine.dto.DocTemplateFieldConfigDto();
        field.setSourceKind("SIGNATURE");
        field.setFieldKey("BRANCH_LEADER.POSITION");
        var signatures = java.util.Map.of("BRANCH_LEADER", signature);
        assertThat((String) ReflectionTestUtils.invokeMethod(service, "resolveFieldValue",
                field, new DocHeader(), java.util.Map.of(), signatures)).isEqualTo("Phó Chi cục trưởng");
        field.setFieldKey("BRANCH_LEADER");
        assertThat((String) ReflectionTestUtils.invokeMethod(service, "resolveFieldValue",
                field, new DocHeader(), java.util.Map.of(), signatures)).isEqualTo("Nguyễn Văn A");
        field.setFieldKey("MISSING.POSITION");
        assertThat((String) ReflectionTestUtils.invokeMethod(service, "resolveFieldValue",
                field, new DocHeader(), java.util.Map.of(), signatures)).isNull();
    }

    @Test
    void editingArchivesLinkedPdfsWithoutDeletingFilesOrChangingRecordedSignatures() {
        DocHeader h = header(AppConstants.ApprovalStatus.PENDING, AppConstants.SignSubmitMode.INTERNAL, SIGNED_KEY);
        DocumentLink link = DocumentLink.builder().linkId(1L).documentId(2L)
                .linkRole(AppConstants.GENERATED_SIGNED_DOCUMENT_LINK_ROLE).build();
        when(documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(
                "DOC_HEADER", 540L, AppConstants.GENERATED_SIGNED_DOCUMENT_LINK_ROLE)).thenReturn(List.of(link));
        when(documentFileRepository.findByDocumentId(2L)).thenReturn(List.of(
                DocumentFile.builder().filePath(SIGNED_KEY).build()));

        ReflectionTestUtils.invokeMethod(service, "archivePreviewFiles", h);

        assertThat(link.getLinkRole()).isEqualTo("GENERATED_SIGNED_DOCUMENT_HISTORY");
        verify(documentLinkRepository).save(link);
        verify(documentRepository, never()).save(any());
        org.mockito.Mockito.verifyNoInteractions(storage, docSignatureRepository);
        verify(documentLinkRepository, never()).delete(any(DocumentLink.class));
        verify(documentFileRepository, never()).deleteAll(org.mockito.ArgumentMatchers.<DocumentFile>anyList());
    }

    @Test
    void editingAlsoPreservesAnEngineSignedFileThatHasNoExistingDocumentLink() {
        DocHeader h = header(AppConstants.ApprovalStatus.CANCELLED, AppConstants.SignSubmitMode.INTERNAL, SIGNED_KEY);
        when(documentRepository.save(any())).thenAnswer(call -> {
            Document d = call.getArgument(0); d.setDocumentId(99L); return d;
        });
        ReflectionTestUtils.invokeMethod(service, "archivePreviewFiles", h);

        var file = ArgumentCaptor.forClass(DocumentFile.class);
        verify(documentFileRepository).save(file.capture());
        assertThat(file.getValue().getFilePath()).isEqualTo(SIGNED_KEY);
        var link = ArgumentCaptor.forClass(DocumentLink.class);
        verify(documentLinkRepository).save(link.capture());
        assertThat(link.getValue().getDocumentId()).isEqualTo(99L);
        assertThat(link.getValue().getLinkRole()).isEqualTo("GENERATED_SIGNED_DOCUMENT_HISTORY");
        org.mockito.Mockito.verifyNoInteractions(storage, docSignatureRepository);
    }

    @Test
    void daDuyetKyTrongHeThong_traBanKySoOCurrentFileKey() {
        header(AppConstants.ApprovalStatus.APPROVED, AppConstants.SignSubmitMode.INTERNAL, SIGNED_KEY);
        when(storage.get(null, SIGNED_KEY)).thenReturn(SIGNED_PDF);

        DocRenderedFileDto view = service.generateForView(540L);

        assertThat(view.getContent()).isEqualTo(SIGNED_PDF);
        assertThat(view.getFileName()).isEqualTo("lnk_x-signed-20261009223208-2e13bdd7.pdf");
        // Không đi tìm bản sinh lại từ mẫu
        verify(documentLinkRepository, never())
                .findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(anyString(), eq(540L), anyString());
    }

    @Test
    void choDuyetCungTraBanKySoMoiNhat() {
        header(AppConstants.ApprovalStatus.PENDING, AppConstants.SignSubmitMode.INTERNAL, SIGNED_KEY);
        when(storage.get(null, SIGNED_KEY)).thenReturn(SIGNED_PDF);

        assertThat(service.generate(540L).getContent()).isEqualTo(SIGNED_PDF);
    }

    @Test
    void approvedDocumentManagementCallbackUsesItsOriginalSignedPdfWithoutRequiringATemplate() {
        header(AppConstants.ApprovalStatus.APPROVED, AppConstants.SignSubmitMode.EXT_SYSTEM, SIGNED_KEY);
        when(storage.get(null, SIGNED_KEY)).thenReturn(SIGNED_PDF);
        assertThat(service.generateForView(540L).getContent()).isEqualTo(SIGNED_PDF);
        verify(documentLinkRepository, never())
                .findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(anyString(), eq(540L), anyString());
    }

    @Test
    void kyNgoaiHeThong_khongDocCurrentFileKey_quayVeBanDongBang() {
        header(AppConstants.ApprovalStatus.APPROVED, AppConstants.SignSubmitMode.EXTERNAL, SIGNED_KEY);

        // Không có bản đóng băng nào ⇒ sinh từ mẫu (ném lỗi vì mock không cấu hình mẫu) — chỉ cần chắc không đọc khoá ký số
        try {
            service.generateForView(540L);
        } catch (RuntimeException ignored) {
            // mẫu chưa mock
        }
        verify(storage, never()).get(any(), eq(SIGNED_KEY));
    }

    private void externalFiles(DocumentFile... files) {
        when(documentLinkRepository.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(
                "DOC_HEADER", 540L, AppConstants.DocLinkRole.EXTERNAL_APPROVAL))
                .thenReturn(List.of(DocumentLink.builder().linkId(9L).documentId(7L).build()));
        when(documentFileRepository.findByDocumentId(7L)).thenReturn(List.of(files));
    }

    @Test
    void trinhDuyetBenNgoai_xemVanBanTraTepPheDuyetDaKy_uuTienPdf() {
        header(AppConstants.ApprovalStatus.APPROVED, AppConstants.SignSubmitMode.EXTERNAL, null);
        externalFiles(DocumentFile.builder().fileName("anh.png").filePath("import/documents/anh.png").build(),
                DocumentFile.builder().fileName("qd-da-ky.pdf").filePath("import/documents/qd.pdf").build());
        when(storage.get(null, "import/documents/qd.pdf")).thenReturn(SIGNED_PDF);

        DocRenderedFileDto view = service.generateForView(540L);

        assertThat(view.getContent()).isEqualTo(SIGNED_PDF);
        assertThat(view.getFileName()).isEqualTo("qd-da-ky.pdf");
        // Không rơi về bản dựng từ mẫu / bản đóng băng
        verify(documentLinkRepository, never()).findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(
                anyString(), eq(540L), eq(AppConstants.GENERATED_DOCUMENT_LINK_ROLE));
    }

    @Test
    void trinhDuyetBenNgoai_tepAnh_traNguyenAnhKhongQuaBoChuyenPdf() {
        header(AppConstants.ApprovalStatus.CANCELLED, AppConstants.SignSubmitMode.EXTERNAL, null);
        externalFiles(DocumentFile.builder().fileName("scan.jpg").filePath("import/documents/scan.jpg").build());
        when(storage.get(null, "import/documents/scan.jpg")).thenReturn(SIGNED_PDF);

        assertThat(service.generateForView(540L).getFileName()).isEqualTo("scan.jpg");
        assertThat(service.generate(540L).getFileName()).isEqualTo("scan.jpg");
    }

    @Test
    void guiNgoaiRoiKyTrongHeThong_vanTraBanKySo() {
        header(AppConstants.ApprovalStatus.APPROVED, AppConstants.SignSubmitMode.INTERNAL, SIGNED_KEY);
        when(storage.get(null, SIGNED_KEY)).thenReturn(SIGNED_PDF);

        assertThat(service.generateForView(540L).getContent()).isEqualTo(SIGNED_PDF);
        verify(documentLinkRepository, never()).findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(
                anyString(), eq(540L), eq(AppConstants.DocLinkRole.EXTERNAL_APPROVAL));
    }
}
