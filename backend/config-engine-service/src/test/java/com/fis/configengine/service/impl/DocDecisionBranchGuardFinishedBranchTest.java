package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Lưu (thêm / sửa) chứng từ vào nhánh đã Kết thúc bị BE chặn khi bật {@code FINISHED_BRANCH_READ_ONLY} cho chiều đó
 * (quyet-dinh-xuat-giao-nhiem-vu.md §6.3) — Báo cáo kết quả (lập sau mốc Kết thúc) vẫn lưu được.
 */
class DocDecisionBranchGuardFinishedBranchTest {

    private static final String EXPORT = AppConstants.Direction.EXPORT;
    private final DocHeader decision = DocHeader.builder().docHeaderId(1L).docTypeCode("QDXH").docNo("QD-CC")
            .direction(EXPORT).build();

    private DocFieldLinkSync links;
    private DocExecutionStatusService status;
    private DocBranchKinds kinds;
    private DocDecisionBranchGuard guard;

    @BeforeEach
    void setUp() {
        links = mock(DocFieldLinkSync.class);
        DocBranchScope scope = mock(DocBranchScope.class);
        status = mock(DocExecutionStatusService.class);
        kinds = mock(DocBranchKinds.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any())).thenAnswer(i -> i.getArgument(0));
        guard = new DocDecisionBranchGuard(links, scope, status, mock(DocDeadlineService.class), messages,
                mock(DocStocktakeReportGuard.class), kinds);

        when(links.linkValues(anyString(), eq(EXPORT), any(), eq(AppConstants.ExecutionStatus.DECISION_LINK_TYPE)))
                .thenReturn(Map.of("Số QĐ", "QD-CC"));
        when(links.findTargetDoc(EXPORT, "QD-CC", null)).thenReturn(Optional.of(decision));
        when(scope.branchesOf(any(), any(), any())).thenReturn(Set.of());
        when(status.appliesTo("QDXH")).thenReturn(true);
        when(status.isFinishExempt("BCKQ")).thenReturn(true);
        when(status.finishedFor(eq(decision), any())).thenReturn(true);
        when(status.statusOf(decision)).thenReturn(AppConstants.ExecutionStatus.COMPLETED);
    }

    @Test
    void savingIntoFinishedBranchIsBlockedWhenRuleOnForDirection() {
        when(kinds.onFor(DocBranchKinds.Rule.FINISHED_BRANCH_READ_ONLY, EXPORT)).thenReturn(true);

        assertThatThrownBy(() -> guard.validate("PXK", EXPORT, Map.of(), Map.of(), null, null))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.branch.finishedReadOnly");
        assertThatCode(() -> guard.validate("BCKQ", EXPORT, Map.of(), Map.of(), null, null)).doesNotThrowAnyException();
    }

    @Test
    void ruleOffKeepsOldBehaviour() {
        assertThatCode(() -> guard.validate("PXK", EXPORT, Map.of(), Map.of(), null, null)).doesNotThrowAnyException();
    }
}
