package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocDecisionTreeDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocConfiguredAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** ⊕ của QĐ Chi cục tự phát sinh đứng gốc ghi trên chính QĐ; QĐ sinh nhánh có lưới Chi cục giữ đường cũ (§4.3.2). */
class DocHeaderStartSelfBranchTest {

    private final DocHeaderRepository repo = mock(DocHeaderRepository.class);
    private final DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
    private final DocExecutionStatusService status = mock(DocExecutionStatusService.class);
    private final DocDecisionTreeService tree = mock(DocDecisionTreeService.class);
    private final DocHeader head = DocHeader.builder().docHeaderId(7L).docTypeCode("QDNH").direction("IMPORT")
            .approvalStatus("DaDuyet").status(1).build();
    private DocHeaderServiceImpl service;

    @BeforeEach
    void setUp() {
        service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(service, "repo", repo);
        ReflectionTestUtils.setField(service, "workflow", workflow);
        ReflectionTestUtils.setField(service, "access", mock(DocConfiguredAccessService.class));
        ReflectionTestUtils.setField(service, "executionStatus", status);
        var access = mock(DocConfiguredAccessService.class);
        ReflectionTestUtils.setField(service, "executionFlow", new DocHeaderExecutionFlow(null, workflow, access, status, mock(DocDeadlineService.class), null, null, tree, mock(DocBranchScope.class)));
        ReflectionTestUtils.setField(service, "guards", new DocHeaderGuards(workflow, null, null, null, null, null));
        when(repo.findByIdForUpdate(7L)).thenReturn(Optional.of(head));
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(workflow.getAttrs(head)).thenReturn(Map.of());
        when(workflow.getGridAttrs(anyLong())).thenReturn(Map.of());
        when(tree.build(head)).thenReturn(new DocDecisionTreeDto());
    }

    @Test
    void selfRaisedDecisionStartsOnItself() {
        when(tree.isSelfBranchHead(head)).thenReturn(true);
        when(tree.selfBranchUnit(head)).thenReturn(10L);

        service.startBranchExecution(7L, 10L);

        verify(status).startSelfBranch(head, 10L, 10L);
        verify(status, never()).startBranch(any(), any(), anySet());
    }

    @Test
    void anchorWithBranchGridKeepsTheGridStart() {
        when(tree.isSelfBranchHead(head)).thenReturn(false);

        service.startBranchExecution(7L, 10L);

        verify(status).startBranch(any(), any(), anySet());
        verify(status, never()).startSelfBranch(any(), any(), any());
    }
}
