package com.fis.category.service.impl;

import com.fis.bpm.client.service.WorkflowDeployService;
import com.fis.category.constants.AppConstants.WfDraftStatus;
import com.fis.category.entity.WfDraft;
import com.fis.category.repository.WfDraftRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Xoá quy trình = xoá MỀM (STATUS=0) + dừng quy trình trong engine — không còn xoá cứng dòng / file XML.
 */
@ExtendWith(MockitoExtension.class)
class WfDraftServiceImplDeleteTest {

    @Mock
    private WfDraftRepository repo;
    @Mock
    private MessageHelper messageHelper;
    @Mock
    private ObjectProvider<WorkflowDeployService> workflowDeployService;
    @Mock
    private WorkflowDeployService engine;

    @InjectMocks
    private WfDraftServiceImpl service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "repo", repo);
        ReflectionTestUtils.setField(service, "workflowDeployService", workflowDeployService);
    }

    private static WfDraft draft(String draftStatus, int status) {
        return WfDraft.builder().id(7L).processKey("NHAP_X").draftStatus(draftStatus).status(status).build();
    }

    @Test
    @DisplayName("Đã đồng bộ: dừng engine theo khoá rồi đặt STATUS=0, không xoá dòng")
    void publishedIsSuspendedThenSoftDeleted() {
        WfDraft entity = draft(WfDraftStatus.PUBLISHED, 1);
        when(repo.findById(7L)).thenReturn(Optional.of(entity));
        when(workflowDeployService.getIfAvailable()).thenReturn(engine);

        service.deleteWfDraft(7L);

        verify(engine).suspendByKey("NHAP_X");
        verify(repo).save(entity);
        verify(repo, never()).deleteById(any());
        assertEquals(0, entity.getStatus());
    }

    @Test
    @DisplayName("Đã đồng bộ mà không có engine: chặn xoá, dòng giữ nguyên")
    void publishedWithoutEngineIsRejected() {
        WfDraft entity = draft(WfDraftStatus.MODIFIED, 1);
        when(repo.findById(7L)).thenReturn(Optional.of(entity));
        when(workflowDeployService.getIfAvailable()).thenReturn(null);
        when(messageHelper.getMessage(anyString())).thenReturn("engine unavailable");

        assertThrows(ValidationException.class, () -> service.deleteWfDraft(7L));

        verify(repo, never()).save(any());
        assertEquals(1, entity.getStatus());
    }

    @Test
    @DisplayName("Bản nháp chưa đồng bộ, không có engine: vẫn xoá mềm được")
    void draftWithoutEngineIsSoftDeleted() {
        WfDraft entity = draft(WfDraftStatus.DRAFT, 1);
        when(repo.findById(7L)).thenReturn(Optional.of(entity));
        when(workflowDeployService.getIfAvailable()).thenReturn(null);

        service.deleteWfDraft(7L);

        verify(repo).save(entity);
        assertEquals(0, entity.getStatus());
    }

    @Test
    @DisplayName("Xoá lần 2: không gọi engine, không ghi DB")
    void deletingTwiceIsNoOp() {
        when(repo.findById(7L)).thenReturn(Optional.of(draft(WfDraftStatus.PUBLISHED, 0)));

        service.deleteWfDraft(7L);

        verify(workflowDeployService, never()).getIfAvailable();
        verify(repo, never()).save(any());
    }
}
