package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocDecisionTreeDto;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Quá hạn thực hiện của QĐ xuất (md §6.4, BR9a/b/c): hạn hiệu lực theo văn bản thay thế mới nhất, khóa từ ngày kế tiếp. */
class DocDeadlineServiceTest {

    private static final LocalDate DEADLINE = LocalDate.of(2026, 10, 9);

    private DocAttrRepository attrRepo;
    private DocReplacementResolver replacement;
    private MessageHelper messageHelper;
    private DocDeadlineService service;

    @BeforeEach
    void setUp() {
        attrRepo = mock(DocAttrRepository.class);
        replacement = mock(DocReplacementResolver.class);
        messageHelper = mock(MessageHelper.class);
        service = new DocDeadlineService(attrRepo, replacement, messageHelper);
        when(replacement.effectiveId(anyLong())).thenAnswer(i -> i.getArgument(0));
        attr("2026-10-09");
    }

    private void attr(String value) {
        attr(1L, value);
    }

    private void attr(Long id, String value) {
        when(attrRepo.findByDocHeaderIdAndFieldKey(id, DocDeadlineService.DEADLINE_ATTR))
                .thenReturn(DocAttr.builder().docHeaderId(id).fieldKey(DocDeadlineService.DEADLINE_ATTR).value(value).build());
    }

    @Test
    void deadlineDayItselfIsStillWorkable() {
        DocDeadlineService.Overdue state = service.overdue(1L, false, DEADLINE);

        assertThat(state.overdue()).isFalse();
        assertThat(state.deadline()).isEqualTo(DEADLINE);
        assertThat(state.days()).isZero();
    }

    @Test
    void lockStartsNextDayAndCountsDaysOver() {
        DocDeadlineService.Overdue state = service.overdue(1L, false, DEADLINE.plusDays(3));

        assertThat(state.overdue()).isTrue();
        assertThat(state.days()).isEqualTo(3);
    }

    @Test
    void completedBranchIsNeverOverdue() {
        assertThat(service.overdue(1L, true, DEADLINE.plusDays(30)).overdue()).isFalse();
    }

    @Test
    void replacementDocumentDeadlineWinsWithoutOverwritingOriginal() {
        // BR9c: văn bản thay thế Đã duyệt (id 2) điều chỉnh thời hạn ⇒ hạn tính theo văn bản mới, mở khoá ngay
        when(replacement.effectiveId(1L)).thenReturn(2L);
        attr(2L, DEADLINE.plusDays(10).toString());

        DocDeadlineService.Overdue state = service.overdue(1L, false, DEADLINE.plusDays(3));

        assertThat(state.overdue()).isFalse();
        assertThat(state.deadline()).isEqualTo(DEADLINE.plusDays(10));
        verify(attrRepo, never()).save(any());
    }

    @Test
    void decisionWithoutDeadlineIsNeverOverdue() {
        when(attrRepo.findByDocHeaderIdAndFieldKey(1L, DocDeadlineService.DEADLINE_ATTR)).thenReturn(null);

        assertThat(service.overdue(1L, false, DEADLINE.plusDays(99)).overdue()).isFalse();
        assertThat(service.effectiveDeadline(1L)).isEmpty();
    }

    @Test
    void vietnameseDateFormatIsAccepted() {
        attr("09/10/2026");

        assertThat(service.effectiveDeadline(1L)).contains(DEADLINE);
    }

    @Test
    void requireNotOverdueThrowsWhenPastDeadline() {
        attr("2000-01-01");

        assertThatThrownBy(() -> service.requireNotOverdue(1L, false)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage(eq("businessMinutes.execution.overdue"), any(), eq("01/01/2000"));
    }

    @Test
    void annotateMarksOverdueOnExportBranchesOnly() {
        attr("2000-01-01");
        DocDecisionTreeDto.Node head = DocDecisionTreeDto.Node.builder().docHeaderId(1L).build();
        DocDecisionTreeDto.Branch branch = DocDecisionTreeDto.Branch.builder().decisions(List.of(head)).build();
        DocDecisionTreeDto tree = DocDecisionTreeDto.builder().branches(List.of(branch)).build();

        service.annotate(tree, "IMPORT");
        assertThat(branch.isOverdue()).isFalse();

        service.annotate(tree, "EXPORT");
        assertThat(branch.isOverdue()).isTrue();
        assertThat(branch.getDeadline()).isEqualTo("2000-01-01");
        assertThat(branch.getOverdueDays()).isPositive();
    }

    @Test
    void annotateSkipsEndedBranch() {
        attr("2000-01-01");
        DocDecisionTreeDto.Node head = DocDecisionTreeDto.Node.builder().docHeaderId(1L).build();
        DocDecisionTreeDto.Branch branch = DocDecisionTreeDto.Branch.builder().decisions(List.of(head)).ended(true).build();

        service.annotate(DocDecisionTreeDto.builder().branches(List.of(branch)).build(), "EXPORT");

        assertThat(branch.isOverdue()).isFalse();
    }
}
