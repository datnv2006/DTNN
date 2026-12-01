package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Quyết định xuất hàng nối lên Quyết định cấp trên qua Số QĐ căn cứ ({@code PARENT_DECISION_NO}); đích tra theo số văn
 * bản lưu ở {@code DECISION_NO} vì {@code DOC_NO} của Quyết định xuất là số tự sinh. Chiều nhập giữ nguyên hành vi cũ.
 */
class DocFieldLinkSyncExportParentTest {
    private final TestExecConfig exec = new TestExecConfig();

    private static final String DECISION = "DECISION";

    private DocHeaderRepository headerRepo;
    private DocFieldLinkSync sync;

    @BeforeEach
    void setUp() {
        DocFieldKeyRepository keyRepo = mock(DocFieldKeyRepository.class);
        when(keyRepo.findByFieldKeyIn(any())).thenReturn(List.of(
                DocFieldKey.builder().fieldKey("DECISION_NO").linkType("DECISION").build(),
                DocFieldKey.builder().fieldKey("PARENT_DECISION_NO").build()));
        // Cấu hình đã seed: QDXH khai DECISION_NO = NONE (số của chính nó), PARENT_DECISION_NO = DECISION
        DocTypeRepository typeRepo = mock(DocTypeRepository.class);
        DocTypeFieldRepository fieldRepo = mock(DocTypeFieldRepository.class);
        for (String code : List.of("QDNH", "QDXH")) {
            when(typeRepo.findByCodeIgnoreCase(code)).thenReturn(
                    Optional.of(DocType.builder().docTypeId((long) code.hashCode()).code(code).build()));
            boolean export = "QDXH".equals(code);
            when(fieldRepo.findByDocTypeId((long) code.hashCode())).thenReturn(List.of(
                    DocTypeField.builder().fieldKey("DECISION_NO").linkType(export ? "NONE" : null).status(1).build(),
                    DocTypeField.builder().fieldKey("PARENT_DECISION_NO").linkType(export ? "DECISION" : null).status(1).build()));
        }
        headerRepo = mock(DocHeaderRepository.class);
        sync = new DocFieldLinkSync(keyRepo, exec, typeRepo, fieldRepo, mock(DocCrossRefRepository.class),
                headerRepo, mock(DocFieldOptionService.class), mock(MessageHelper.class));
        exec.set("doc-type-codes", "QDNH,QDXH");
    }

    private Map<String, String> linked(String docType, String direction) {
        return sync.linkValues(docType, direction,
                Map.of("DECISION_NO", "QD-02", "PARENT_DECISION_NO", "QD-01"), DECISION);
    }

    @Test
    void exportDecisionLinksParentNumberOnly() {
        assertThat(linked("QDXH", "EXPORT").values()).containsExactly("QD-01");
    }

    @Test
    void importDecisionUnchanged() {
        assertThat(linked("QDNH", "IMPORT").values()).containsExactly("QD-02");
    }

    @Test
    void exportFallsBackToDecisionNumberWhenDocNoMisses() {
        DocHeader parent = DocHeader.builder().docHeaderId(7L).status(1).build();
        when(headerRepo.findByDirectionAndDocNoOrderByDocHeaderIdDesc("EXPORT", "QD-01")).thenReturn(List.of());
        when(headerRepo.findDecisionsByDecisionNo("EXPORT", List.of("QDNH", "QDXH"), "QD-01"))
                .thenReturn(List.of(parent));
        assertThat(sync.findTargetDoc("EXPORT", "QD-01", 9L)).contains(parent);
    }

    @Test
    void importDoesNotFallBack() {
        when(headerRepo.findByDirectionAndDocNoOrderByDocHeaderIdDesc("IMPORT", "QD-01")).thenReturn(List.of());
        assertThat(sync.findTargetDoc("IMPORT", "QD-01", 9L)).isEmpty();
        verify(headerRepo, never()).findDecisionsByDecisionNo(anyString(), anyList(), anyString());
    }

    @Test
    void fallbackSkipsSelf() {
        DocHeader self = DocHeader.builder().docHeaderId(9L).status(1).build();
        when(headerRepo.findByDirectionAndDocNoOrderByDocHeaderIdDesc("EXPORT", "QD-01")).thenReturn(List.of());
        when(headerRepo.findDecisionsByDecisionNo(anyString(), anyList(), anyString())).thenReturn(List.of(self));
        assertThat(sync.findTargetDoc("EXPORT", "QD-01", 9L)).isEmpty();
    }
}
