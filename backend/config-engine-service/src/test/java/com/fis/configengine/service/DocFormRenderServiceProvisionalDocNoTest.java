package com.fis.configengine.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.configengine.dto.DocFormFieldRenderDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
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
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** ACTION_POLICY externalDocNo: QDNH chưa ban hành không hiện số tạm ở ô Số văn bản (quan-ly-van-ban.md — số cấp khi duyệt). */
class DocFormRenderServiceProvisionalDocNoTest {

    private DocHeaderRepository headerRepo;
    private DocWorkflowSupport workflow;
    private DocTypePolicyService policies;
    private DocFormRenderService service;

    @BeforeEach
    void setUp() {
        DocTypeRepository docTypeRepo = mock(DocTypeRepository.class);
        when(docTypeRepo.findByCodeIgnoreCase(any())).thenReturn(Optional.of(
                DocType.builder().docTypeId(1L).code("QDNH").build()));
        DocTypeFieldRepository fieldRepo = mock(DocTypeFieldRepository.class);
        when(fieldRepo.findByDocTypeId(any())).thenReturn(List.of(DocTypeField.builder()
                .docTypeFieldId(10L).docTypeId(1L).fieldKey("DOC_NO").widget("LABEL").status(1).build()));
        DocFieldKeyRepository keyRepo = mock(DocFieldKeyRepository.class);
        when(keyRepo.findByFieldKeyIn(any())).thenReturn(List.of());
        DocFieldRuleRepository ruleRepo = mock(DocFieldRuleRepository.class);
        when(ruleRepo.findByDocTypeFieldIdIn(any())).thenReturn(List.of());
        headerRepo = mock(DocHeaderRepository.class);
        workflow = mock(DocWorkflowSupport.class);
        policies = mock(DocTypePolicyService.class);
        DocumentLinkRepository linkRepo = mock(DocumentLinkRepository.class);
        when(linkRepo.findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdDesc(any(), any(), any())).thenReturn(List.of());
        service = new DocFormRenderService(docTypeRepo, mock(DocExecutionStatusService.class), mock(DocSignPermission.class),
                fieldRepo, mock(DocTypeSectionRepository.class), mock(DocTypeGridRepository.class), keyRepo, ruleRepo,
                headerRepo, workflow, mock(MessageHelper.class), policies,
                mock(DocTypeLookupRepository.class), mock(DocTypeLookupMapRepository.class),
                mock(DocConfiguredAccessService.class));
        ReflectionTestUtils.setField(service, "documentLinkRepository", linkRepo);
    }

    private Object docNoShown(String status, boolean externalDocNo) {
        DocHeader h = DocHeader.builder().docHeaderId(5L).docTypeCode("QDNH").docNo("QDNH/0009/2026/KV1")
                .approvalStatus(status).build();
        when(headerRepo.findById(5L)).thenReturn(Optional.of(h));
        when(workflow.getAttrs(h)).thenReturn(Map.of("DOC_NO", "QDNH/0009/2026/KV1"));
        when(policies.externalDocNo("QDNH")).thenReturn(externalDocNo);
        return service.renderForm("QDNH", 5L, null).getFields().stream()
                .filter(f -> "DOC_NO".equals(f.getFieldKey())).findFirst().map(DocFormFieldRenderDto::getValue).orElse(null);
    }

    @Test
    void unissuedDocumentHidesProvisionalNumber() {
        for (String status : List.of("DuThao", "ChoDuyet", "TuChoi", "DaHuy")) {
            assertNull(docNoShown(status, true), status);
        }
    }

    @Test
    void unissuedDocumentHasNoFormDocNoForDeleteMessage() {
        docNoShown("DuThao", true);
        assertNull(service.renderForm("QDNH", 5L, null).getDocNo());
        docNoShown("DaDuyet", true);
        assertEquals("QDNH/0009/2026/KV1", service.renderForm("QDNH", 5L, null).getDocNo());
    }

    @Test
    void approvedDocumentOrDocTypeWithoutPolicyKeepsNumber() {
        assertEquals("QDNH/0009/2026/KV1", docNoShown("DaDuyet", true));
        assertEquals("QDNH/0009/2026/KV1", docNoShown("DuThao", false));
    }
}
