package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Nhánh đã Kết thúc / quá hạn ⇒ chỉ xem cả ở BE (quyet-dinh-xuat-giao-nhiem-vu.md §6.3, §6.4 — 28/10/2026): Xóa · Gửi duyệt ·
 * Phê duyệt · Từ chối bị chặn theo luật bật theo chiều; Báo cáo kết quả chỉ miễn khoá Kết thúc, không miễn quá hạn.
 */
class DocBranchActionGuardTest {

    private DocBranchKinds kinds;
    private DocBranchCancelLock cancelLock;
    private DocExecutionStatusService status;
    private DocDeadlineService deadline;
    private DocBasisLinks basisLinks;
    private DocHeaderRepository headers;
    private DocBranchActionGuard guard;

    private final DocHeader decision = DocHeader.builder().docHeaderId(1L).docTypeCode("QDXH").docNo("QD-CC")
            .direction(AppConstants.Direction.EXPORT).status(1).build();
    private final DocHeader pxk = DocHeader.builder().docHeaderId(2L).docTypeCode("PXK").docNo("PXK-1")
            .direction(AppConstants.Direction.EXPORT).status(1).build();
    private final DocHeader bckq = DocHeader.builder().docHeaderId(3L).docTypeCode("BCKQ").docNo("BCKQ-1")
            .direction(AppConstants.Direction.EXPORT).status(1).build();

    @BeforeEach
    void setUp() {
        kinds = mock(DocBranchKinds.class);
        cancelLock = mock(DocBranchCancelLock.class);
        status = mock(DocExecutionStatusService.class);
        deadline = mock(DocDeadlineService.class);
        basisLinks = mock(DocBasisLinks.class);
        headers = mock(DocHeaderRepository.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any())).thenAnswer(i -> i.getArgument(0));
        guard = new DocBranchActionGuard(kinds, cancelLock, status, deadline, basisLinks, headers, messages);

        when(status.appliesTo("QDXH")).thenReturn(true);
        when(status.isFinishExempt("BCKQ")).thenReturn(true);
        when(basisLinks.parentIds(anyLong())).thenReturn(List.of(1L));
        when(headers.findActiveById(1L)).thenReturn(Optional.of(decision));
        when(cancelLock.finishedBranchDecision(any())).thenReturn(Optional.of(decision));
    }

    @Test
    void finishedBranchBlocksActionsExceptAfterFinishDocType() {
        when(kinds.onFor(DocBranchKinds.Rule.FINISHED_BRANCH_READ_ONLY, AppConstants.Direction.EXPORT)).thenReturn(true);

        assertThatThrownBy(() -> guard.requireActionAllowed(pxk)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.branch.finishedReadOnly");
        assertThatCode(() -> guard.requireActionAllowed(bckq)).doesNotThrowAnyException();
    }

    @Test
    void rulesOffOrOtherDirectionChangeNothing() {
        DocHeader importDoc = DocHeader.builder().docHeaderId(4L).docTypeCode("PNK")
                .direction(AppConstants.Direction.IMPORT).build();
        when(kinds.onFor(any(), eq(AppConstants.Direction.EXPORT))).thenReturn(true);

        assertThatCode(() -> guard.requireActionAllowed(importDoc)).doesNotThrowAnyException();
        verify(deadline, never()).requireNotOverdue(anyLong(), anyBoolean());
    }

    @Test
    void overdueBranchBlocksActionsIncludingResultReport() {
        when(kinds.onFor(DocBranchKinds.Rule.OVERDUE_BRANCH_READ_ONLY, AppConstants.Direction.EXPORT)).thenReturn(true);
        when(status.statusOf(decision)).thenReturn(AppConstants.ExecutionStatus.IN_PROGRESS);
        doThrow(new ValidationException("businessMinutes.execution.overdue")).when(deadline).requireNotOverdue(1L, false);

        assertThatThrownBy(() -> guard.requireActionAllowed(pxk)).hasMessage("businessMinutes.execution.overdue");
        assertThatThrownBy(() -> guard.requireActionAllowed(bckq)).hasMessage("businessMinutes.execution.overdue");
        // chính Quyết định cũng xét hạn của nó
        assertThatThrownBy(() -> guard.requireActionAllowed(decision)).hasMessage("businessMinutes.execution.overdue");
    }

    @Test
    void completedBranchIsNotOverdue() {
        when(kinds.onFor(DocBranchKinds.Rule.OVERDUE_BRANCH_READ_ONLY, AppConstants.Direction.EXPORT)).thenReturn(true);
        when(status.statusOf(decision)).thenReturn(AppConstants.ExecutionStatus.COMPLETED);

        guard.requireActionAllowed(bckq);

        verify(deadline).requireNotOverdue(1L, true);
    }
}
