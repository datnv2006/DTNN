package com.fis.configengine.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocumentLink;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocFieldRuleRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeGridRepository;
import com.fis.configengine.repository.DocTypeLookupMapRepository;
import com.fis.configengine.repository.DocTypeLookupRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.DocTypeSectionRepository;
import com.fis.configengine.repository.DocumentLinkRepository;
import com.fis.configengine.service.approval.DocSignPermission;
import com.fis.configengine.service.impl.DocExecutionStatusService;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.helper.MessageHelper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Cờ {@code printable} của form: chỉ {@code false} khi loại chứng từ không khai mẫu in VÀ bản ghi không có văn bản lưu nào
 * (E2E 30/10 G-03: Nhập hàng vào kho không có bản in nhưng vẫn hiện nút Xem văn bản ⇒ bấm là lỗi "chưa có mẫu in").
 */
class DocFormRenderServicePrintableTest {

    private DocTypeRepository docTypeRepo;
    private DocHeaderRepository headerRepo;
    private DocumentLinkRepository linkRepo;
    private DocFormRenderService service;

    @BeforeEach
    void setUp() {
        docTypeRepo = mock(DocTypeRepository.class);
        DocTypeFieldRepository fieldRepo = mock(DocTypeFieldRepository.class);
        DocFieldKeyRepository keyRepo = mock(DocFieldKeyRepository.class);
        DocFieldRuleRepository ruleRepo = mock(DocFieldRuleRepository.class);
        when(fieldRepo.findByDocTypeId(any())).thenReturn(List.of());
        when(keyRepo.findByFieldKeyIn(any())).thenReturn(List.of());
        when(ruleRepo.findByDocTypeFieldIdIn(any())).thenReturn(List.of());
        headerRepo = mock(DocHeaderRepository.class);
        linkRepo = mock(DocumentLinkRepository.class);
        when(linkRepo.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(any(), any(), any())).thenReturn(List.of());
        service = new DocFormRenderService(docTypeRepo, mock(DocExecutionStatusService.class), mock(DocSignPermission.class),
                fieldRepo, mock(DocTypeSectionRepository.class), mock(DocTypeGridRepository.class), keyRepo, ruleRepo,
                headerRepo, mock(DocWorkflowSupport.class), mock(MessageHelper.class), mock(DocTypePolicyService.class),
                mock(DocTypeLookupRepository.class), mock(DocTypeLookupMapRepository.class),
                mock(DocConfiguredAccessService.class));
        ReflectionTestUtils.setField(service, "documentLinkRepository", linkRepo);
    }

    private void docType(String templatePath) {
        when(docTypeRepo.findByCodeIgnoreCase(any())).thenReturn(Optional.of(
                DocType.builder().docTypeId(1L).code("CT").templatePath(templatePath).build()));
    }

    private void header(long id, String currentFileKey) {
        when(headerRepo.findById(id)).thenReturn(Optional.of(DocHeader.builder().docHeaderId(id).docTypeCode("CT")
                .approvalStatus("DaDuyet").currentFileKey(currentFileKey).build()));
    }

    @Test
    void docTypeWithTemplateIsPrintableWithOrWithoutRecord() {
        docType("doc-templates/ct.docx");
        header(5L, null);
        assertEquals(true, service.renderForm("CT", null, null).getPrintable());
        assertEquals(true, service.renderForm("CT", 5L, null).getPrintable());
    }

    @Test
    void noTemplateAndNoStoredDocumentIsNotPrintable() {
        docType(" ");
        header(5L, null);
        assertEquals(false, service.renderForm("CT", null, null).getPrintable(), "lập mới: không mẫu ⇒ không xem được");
        assertEquals(false, service.renderForm("CT", 5L, null).getPrintable());
    }

    @Test
    void noTemplateButStoredDocumentIsPrintable() {
        docType(null);
        header(5L, "signed/ct-5.pdf");
        assertEquals(true, service.renderForm("CT", 5L, null).getPrintable(), "bản ký số hiện hành (vd QĐ ký ở QLVB)");

        header(6L, null);
        when(linkRepo.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(AppConstants.DOC_HEADER_OBJECT_TYPE, 6L,
                AppConstants.GENERATED_DOCUMENT_LINK_ROLE)).thenReturn(List.of(new DocumentLink()));
        assertEquals(true, service.renderForm("CT", 6L, null).getPrintable(), "bản đóng băng lúc trình");
    }

    @Test
    void noTemplateButExternallyApprovedWithSignedFileIsPrintable() {
        docType(null);
        when(headerRepo.findById(7L)).thenReturn(Optional.of(DocHeader.builder().docHeaderId(7L).docTypeCode("CT")
                .approvalStatus("DaDuyet").signSubmitMode(AppConstants.SignSubmitMode.EXTERNAL).build()));
        assertEquals(false, service.renderForm("CT", 7L, null).getPrintable(), "duyệt ngoài nhưng chưa gắn tệp");
        when(linkRepo.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(AppConstants.DOC_HEADER_OBJECT_TYPE, 7L,
                AppConstants.DocLinkRole.EXTERNAL_APPROVAL)).thenReturn(List.of(new DocumentLink()));
        assertEquals(true, service.renderForm("CT", 7L, null).getPrintable(), "tệp phê duyệt đã ký");
    }
}
