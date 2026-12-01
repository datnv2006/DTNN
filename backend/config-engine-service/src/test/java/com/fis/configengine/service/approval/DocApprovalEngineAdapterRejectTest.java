package com.fis.configengine.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mockStatic;

import com.fis.approval.model.ApprovalOutcome;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.core.util.CoreUtils;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** Từ chối ghi REJECTED_AT/BY — nguồn cột Ngày xử lý (quy-uoc-ql-nk.md: Từ chối = ngày từ chối). */
class DocApprovalEngineAdapterRejectTest {

    private final DocApprovalEngineAdapter adapter =
            new DocApprovalEngineAdapter(null, null, null, null, null, null, null, null, null);

    @Test
    void rejectStampsTimeAndUser() {
        DocHeader doc = new DocHeader();
        doc.setApprovalStatus(AppConstants.ApprovalStatus.PENDING);
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("truongdiemkho.hn01");
            adapter.apply(doc, new ApprovalOutcome(ApprovalOutcome.State.REJECTED, null, null, List.of()));
        }
        assertThat(doc.getApprovalStatus()).isEqualTo(AppConstants.ApprovalStatus.REJECTED);
        assertThat(doc.getRejectedAt()).isAfter(before);
        assertThat(doc.getRejectedBy()).isEqualTo("truongdiemkho.hn01");
    }

    @Test
    void externalCallbackRejectHasNoUserAndPendingDoesNotTouchRejectColumns() {
        DocHeader doc = new DocHeader();
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn(null);
            adapter.apply(doc, new ApprovalOutcome(ApprovalOutcome.State.REJECTED, null, null, List.of()));
        }
        assertThat(doc.getRejectedAt()).isNotNull();
        assertThat(doc.getRejectedBy()).isNull();

        DocHeader pending = new DocHeader();
        adapter.apply(pending, new ApprovalOutcome(ApprovalOutcome.State.PENDING, null, null, List.of()));
        assertThat(pending.getRejectedAt()).isNull();
        assertThat(pending.getRejectedBy()).isNull();
    }

    /** B5: Từ chối, và gửi lại bản đã Từ chối, làm mới trạng thái chứng từ serial của phiếu; gửi bản Dự thảo thì không. */
    @Test
    void rejectAndResubmitRefreshSerialProgressOfTheVoucher() {
        com.fis.configengine.service.impl.DocSerialProgress progress =
                org.mockito.Mockito.mock(com.fis.configengine.service.impl.DocSerialProgress.class);
        adapter.setSerialProgress(progress);
        DocHeader doc = new DocHeader();
        doc.setApprovalStatus(AppConstants.ApprovalStatus.PENDING);
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("u");
            adapter.apply(doc, new ApprovalOutcome(ApprovalOutcome.State.REJECTED, null, null, List.of()));
            org.mockito.Mockito.verify(progress).onVoucherStatusChanged(doc);
            adapter.apply(doc, new ApprovalOutcome(ApprovalOutcome.State.PENDING, null, null, List.of()));
            org.mockito.Mockito.verify(progress, org.mockito.Mockito.times(2)).onVoucherStatusChanged(doc);
            DocHeader draft = new DocHeader();
            draft.setApprovalStatus(AppConstants.ApprovalStatus.DRAFT);
            adapter.apply(draft, new ApprovalOutcome(ApprovalOutcome.State.PENDING, null, null, List.of()));
            org.mockito.Mockito.verify(progress, org.mockito.Mockito.never()).onVoucherStatusChanged(draft);
        }
    }
}
