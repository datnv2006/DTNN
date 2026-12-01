package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Kết thúc xuất hàng khi nhánh QĐ chưa có chứng từ: báo theo tài liệu QĐ xuất mục 6.3. Chiều nhập giữ thông báo cũ.
 */
class DocExecutionStatusFinishExportTest {
    private TestExecConfig exec;

    private DocExecutionStatusService service;

    @BeforeEach
    void setUp() {
        MessageHelper messageHelper = mock(MessageHelper.class);
        when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(messageHelper.getMessage("businessMinutes.execution.finish.exportEmpty")).thenReturn("export-empty");
        when(messageHelper.getMessage("businessMinutes.execution.finish.invalid", "executionStatus.ChuaThucHien"))
                .thenReturn("import-invalid");
        var headerRepo = mock(DocHeaderRepository.class);
        var workflow = mock(DocWorkflowSupport.class);
        var branchScope = mock(DocBranchScope.class);
        var c = new DocExecutionCollaborators(mock(DocCrossRefRepository.class), headerRepo, workflow, branchScope);
        exec = c.exec;
        service = new DocExecutionStatusService(headerRepo, exec, mock(DocAttrRepository.class), mock(DocAttrService.class),
                messageHelper, workflow, branchScope, new com.fasterxml.jackson.databind.ObjectMapper(),
                c.replacement, c.basisLinks, c.branchKinds, c.stocktakeRules);
        exec.set("doc-type-codes", "QDNH,QDXH");
    }

    private static DocHeader decision(String code, String direction) {
        return DocHeader.builder().docHeaderId(1L).docTypeCode(code).direction(direction).status(1).build();
    }

    @Test
    void exportBranchWithoutDocumentsIsBlockedWithExportMessage() {
        DocHeader exportDecision = decision("QDXH", "EXPORT");
        assertThatThrownBy(() -> service.finish(exportDecision))
                .isInstanceOf(ValidationException.class).hasMessage("export-empty");
    }

    @Test
    void importKeepsOldMessage() {
        DocHeader importDecision = decision("QDNH", "IMPORT");
        assertThatThrownBy(() -> service.finish(importDecision))
                .isInstanceOf(ValidationException.class).hasMessage("import-invalid");
    }
}
