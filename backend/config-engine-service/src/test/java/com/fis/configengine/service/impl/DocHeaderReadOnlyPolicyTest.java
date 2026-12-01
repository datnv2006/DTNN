package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocCrossRefDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DocHeaderReadOnlyPolicyTest {
    @Mock private DocTypePolicyService policy;
    @Mock private DocHeaderRepository repository;
    @Mock private MessageHelper messageHelper;
    @Mock private DocTypeNumbering numbering;
    @Mock private DocWorkflowSupport workflow;
    @InjectMocks private DocHeaderServiceImpl service;
    private AutoCloseable mocks;

    @BeforeEach void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        ReflectionTestUtils.setField(service, "repo", repository);
        var header = DocHeader.builder().docHeaderId(1L).docTypeCode("CUSTOM_READONLY")
                .direction("IMPORT").approvalStatus("DaDuyet").status(1).build();
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(header));
        when(repository.findActiveById(1L)).thenReturn(Optional.of(header));
        when(policy.readOnlyRecord("CUSTOM_READONLY")).thenReturn(true);
        when(messageHelper.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
    }

    @AfterEach void close() throws Exception { mocks.close(); }

    @ParameterizedTest @ValueSource(strings = {"create", "standalone", "update", "delete", "clone", "links", "submit", "approve", "reject", "cancel"})
    void readOnlyPolicyBlocksDirectApiMutationsBeforeSavingOrIssuingNumbers(String operation) {
        var dto = DocHeaderDto.builder().docHeaderId(1L).docTypeCode("CUSTOM_READONLY").direction("IMPORT").build();
        List<DocCrossRefDto> noLinks = List.of();
        ThrowingCallable call = switch (operation) {
            case "create" -> () -> service.createMinutes(dto);
            case "standalone" -> () -> service.createStandalone(dto);
            case "update" -> () -> service.updateMinutes(dto);
            case "delete" -> () -> service.deleteMinutes(1L);
            case "clone" -> () -> service.clone(1L);
            case "links" -> () -> service.replaceLinks(1L, noLinks);
            case "submit" -> () -> service.submit(1L, null);
            case "approve" -> () -> service.approve(1L, "test-pin");
            case "reject" -> () -> service.reject(1L, "test-reason");
            case "cancel" -> () -> service.cancel(1L, "test-reason");
            default -> throw new AssertionError(operation);
        };
        assertThatThrownBy(call).isInstanceOf(ValidationException.class).hasMessage("businessMinutes.policy.readOnly");
        verify(repository, never()).save(any());
        verifyNoInteractions(numbering);
    }
}
