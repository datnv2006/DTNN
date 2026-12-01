package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocConfiguredAccessService;
import com.fis.configengine.service.DocTypePolicyService;
import jakarta.validation.ValidationException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.Map;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocHeaderConfiguredWriteTest {
    @ParameterizedTest
    @ValueSource(strings={"submit","links","finish","finishBranch","startBranch"})
    void viewOnlyAccountCannotMutateTheDocumentThroughOtherEndpoints(String operation) {
        var repo=mock(DocHeaderRepository.class);
        var workflow=mock(DocWorkflowSupport.class);
        var access=mock(DocConfiguredAccessService.class);
        var status=mock(DocExecutionStatusService.class);
        var service=mock(DocHeaderServiceImpl.class,CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(service,"repo",repo);
        ReflectionTestUtils.setField(service,"workflow",workflow);
        ReflectionTestUtils.setField(service,"access",access);
        ReflectionTestUtils.setField(service,"executionStatus",status);
        ReflectionTestUtils.setField(service,"docTypePolicyService",mock(DocTypePolicyService.class));
        ReflectionTestUtils.setField(service,"executionFlow",new DocHeaderExecutionFlow(null,workflow,access,status,null,null,null,mock(DocDecisionTreeService.class),null));
        ReflectionTestUtils.setField(service,"guards",new DocHeaderGuards(workflow,null,null,null,null,null));
        var header=new DocHeader();header.setDocHeaderId(1L);header.setDocTypeCode("CUSTOM");
        when(repo.findByIdForUpdate(1L)).thenReturn(Optional.of(header));
        when(workflow.getAttrs(header)).thenReturn(Map.of("AREA","10"));
        when(workflow.getGridAttrs(1L)).thenReturn(Map.of());
        doThrow(new ValidationException("Read only")).when(access).requireRecord(eq("CUSTOM"),anyMap(),anyMap(),eq(true));
        ThrowingCallable call = switch(operation) {
            case "submit" -> () -> service.submit(1L,null);
            case "links" -> () -> service.replaceLinks(1L,null);
            case "finishBranch" -> () -> service.finishExecution(1L,null,6L);
            case "startBranch" -> () -> service.startBranchExecution(1L,6L);
            default -> () -> service.finishExecution(1L,null,null);
        };
        assertThatThrownBy(call).isInstanceOf(ValidationException.class).hasMessage("Read only");
        verify(repo,never()).save(any());
        verifyNoInteractions(status);
    }
}
