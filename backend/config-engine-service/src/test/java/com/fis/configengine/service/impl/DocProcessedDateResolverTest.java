package com.fis.configengine.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocSignatureRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Cột Ngày xử lý (quy-uoc-ql-nk.md): Đã duyệt = ngày ký số · Từ chối = ngày từ chối · Đã hủy = ngày hủy · còn lại trống. */
class DocProcessedDateResolverTest {

    private final DocSignatureRepository signatures = mock(DocSignatureRepository.class);
    private final DocProcessedDateResolver resolver = new DocProcessedDateResolver(signatures);

    private static DocHeader doc(long id, String status) {
        DocHeader d = new DocHeader();
        d.setDocHeaderId(id);
        d.setApprovalStatus(status);
        return d;
    }

    @Test
    void dateFollowsStatus() {
        DocHeader approved = doc(1, AppConstants.ApprovalStatus.APPROVED);
        approved.setApprovedDate(LocalDate.of(2026, 10, 20));
        DocHeader rejected = doc(2, AppConstants.ApprovalStatus.REJECTED);
        rejected.setRejectedAt(LocalDateTime.of(2026, 10, 21, 9, 30));
        DocHeader cancelled = doc(3, AppConstants.ApprovalStatus.CANCELLED);
        cancelled.setCancelledAt(LocalDateTime.of(2026, 10, 22, 23, 59));
        DocHeader pending = doc(4, AppConstants.ApprovalStatus.PENDING);
        pending.setRejectedAt(LocalDateTime.of(2026, 10, 1, 8, 0));      // lần từ chối cũ, đã gửi duyệt lại
        DocHeader draft = doc(5, AppConstants.ApprovalStatus.DRAFT);
        when(signatures.lastSignedAt(eq("DOC_HEADER"), anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[] {1L, LocalDateTime.of(2026, 10, 19, 16, 5)}));

        Map<Long, LocalDate> dates = resolver.resolve(List.of(approved, rejected, cancelled, pending, draft));

        assertThat(dates).containsExactlyInAnyOrderEntriesOf(Map.of(
                1L, LocalDate.of(2026, 10, 19),           // ngày ký số cuối, không phải APPROVED_DATE
                2L, LocalDate.of(2026, 10, 21),
                3L, LocalDate.of(2026, 10, 22)));
        verify(signatures).lastSignedAt("DOC_HEADER", List.of(1L));
    }

    @Test
    void approvedOutsideUsesExternalDateThenApprovedDate() {
        DocHeader external = doc(1, AppConstants.ApprovalStatus.APPROVED);
        external.setSignSubmitMode("EXTERNAL");
        external.setExtApprovalDate(LocalDate.of(2026, 10, 10));
        external.setApprovedDate(LocalDate.of(2026, 10, 12));
        assertThat(DocProcessedDateResolver.processedDate(external, LocalDateTime.of(2026, 10, 11, 0, 0)))
                .isEqualTo(LocalDate.of(2026, 10, 10));

        DocHeader legacy = doc(2, AppConstants.ApprovalStatus.APPROVED);
        legacy.setApprovedDate(LocalDate.of(2026, 9, 30));
        assertThat(DocProcessedDateResolver.processedDate(legacy, null)).isEqualTo(LocalDate.of(2026, 9, 30));
    }

    @Test
    void noApprovedRowSkipsSignatureQueryAndAttrsKeepOtherKeys() {
        assertThat(resolver.resolve(List.of(doc(1, AppConstants.ApprovalStatus.DRAFT)))).isEmpty();
        verify(signatures, never()).lastSignedAt(eq("DOC_HEADER"), anyCollection());

        Map<String, String> withDate = DocProcessedDateResolver.withProcessedDate(Map.of("DOC_NO", "PNK-1"),
                LocalDate.of(2026, 10, 29));
        assertThat(withDate).containsEntry("DOC_NO", "PNK-1").containsEntry("PROCESSED_AT", "2026-10-29");
        assertThat(DocProcessedDateResolver.withProcessedDate(withDate, null)).doesNotContainKey("PROCESSED_AT");
        assertThat(DocProcessedDateResolver.withProcessedDate(null, null)).isEmpty();
    }
}
