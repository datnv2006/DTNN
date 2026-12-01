package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.core.helper.MessageHelper;
import com.fis.bpm.client.service.WorkflowStartService;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Khoá Hủy chứng từ khi nhánh Chi cục đã Kết thúc nhập hàng (quy-uoc-ql-nk.md §4). */
class DocBranchCancelLockTest {

    private final DocExecutionStatusService status = mock(DocExecutionStatusService.class);
    private final DocBasisLinks basisLinks = mock(DocBasisLinks.class);
    private final DocBranchScope branchScope = mock(DocBranchScope.class);
    private final DocHeaderRepository repo = mock(DocHeaderRepository.class);
    private DocBranchCancelLock lock;

    private final DocHeader decision = DocHeader.builder().docHeaderId(2L).docNo("GNV-A").docTypeCode("QDNH")
            .direction("IMPORT").status(1).build();
    private final DocHeader receipt = DocHeader.builder().docHeaderId(6L).docNo("PNK-06").docTypeCode("PNK")
            .direction("IMPORT").approvalStatus("DaDuyet").status(1).build();

    @BeforeEach
    void setUp() {
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        lock = new DocBranchCancelLock(status, basisLinks, branchScope, repo, messages);
        when(status.appliesTo("QDNH")).thenReturn(true);
        when(basisLinks.parentIds(6L)).thenReturn(List.of(2L));
        when(repo.findActiveById(2L)).thenReturn(Optional.of(decision));
        when(branchScope.branchesOf(receipt)).thenReturn(Set.of(10L));
        when(status.finishMark(any())).thenReturn(new DocExecutionStatusService.FinishMark(false, Set.of()));
    }

    @Test
    void documentOfAFinishedBranchIsLocked() {
        when(status.finishMark(decision)).thenReturn(new DocExecutionStatusService.FinishMark(false, Set.of("10")));

        assertThat(lock.locked(receipt)).isTrue();
        assertThatThrownBy(() -> lock.requireNotLocked(receipt)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.cancel.branchFinished");
    }

    @Test
    void documentOfARunningBranchIsNotLocked() {
        assertThat(lock.locked(receipt)).isFalse();
        lock.requireNotLocked(receipt);
    }

    @Test
    void afterFinishTypesAndExportAreNeverLocked() {
        when(status.finishMark(any())).thenReturn(DocExecutionStatusService.FinishMark.ALL);
        when(status.isFinishExempt("BCKQ")).thenReturn(true);
        receipt.setDocTypeCode("BCKQ");
        assertThat(lock.locked(receipt)).isFalse();
        receipt.setDocTypeCode("PNK");
        receipt.setDirection("EXPORT");
        assertThat(lock.locked(receipt)).isFalse();
    }

    @Test
    void completedDecisionItselfIsLocked() {
        when(status.statusOf(decision)).thenReturn("HoanThanh");
        assertThat(lock.locked(decision)).isTrue();
        when(status.statusOf(decision)).thenReturn("DangThucHien");
        assertThat(lock.locked(decision)).isFalse();
    }

    @Test
    void otherBranchFinishedDoesNotLock() {
        when(status.finishMark(decision)).thenReturn(new DocExecutionStatusService.FinishMark(false, Set.of("11")));
        assertThat(lock.locked(receipt)).isFalse();
    }

    /**
     * Danh sách: cùng luật với {@link DocBranchCancelLock#locked}, nhưng QĐ cha chung chỉ đọc mốc một lần, QĐ dùng lại
     * Trạng thái thực hiện đã tính, bản không Hủy được (Dự thảo) không tra, Chi cục chỉ tra khi QĐ cha có mốc.
     */
    @Test
    void pageFlagsReadEachParentOnceAndReuseKnownStatus() {
        DocHeader receipt2 = DocHeader.builder().docHeaderId(7L).docNo("PNK-07").docTypeCode("PNK")
                .direction("IMPORT").approvalStatus("ChoDuyet").status(1).build();
        DocHeader draft = DocHeader.builder().docHeaderId(8L).docNo("PNK-08").docTypeCode("PNK")
                .direction("IMPORT").approvalStatus("DuThao").status(1).build();
        decision.setApprovalStatus("DaDuyet");
        when(basisLinks.parentIds(7L)).thenReturn(List.of(2L));
        when(branchScope.branchesOf(receipt2)).thenReturn(Set.of(11L));
        when(status.finishMark(decision)).thenReturn(new DocExecutionStatusService.FinishMark(false, Set.of("10")));

        Set<Long> locked = lock.lockedIds(List.of(receipt, receipt2, draft, decision), java.util.Map.of(2L, "HoanThanh"));

        assertThat(locked).containsExactlyInAnyOrder(6L, 2L);
        verify(status, times(1)).finishMark(decision);
        verify(repo, times(1)).findActiveById(2L);
        verify(status, never()).statusOf(any());
        verify(basisLinks, never()).parentIds(8L);
    }

    @Test
    void pageFlagsSkipBranchLookupWhenParentHasNoFinishMark() {
        assertThat(lock.lockedIds(List.of(receipt), java.util.Map.of())).isEmpty();
        verify(branchScope, never()).branchesOf(any(DocHeader.class));
    }

    /** Danh sách chỉ tính cờ cho dòng có nút Hủy (FE getRowActionSet) — loại không trình ký / Chờ duyệt không cho Hủy thì bỏ. */
    @Test
    void listComputesFlagOnlyWhereCancelIsOffered() {
        var service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);
        var types = mock(com.fis.configengine.repository.DocTypeRepository.class);
        ReflectionTestUtils.setField(service, "docTypeRepository", types);
        var signed = new com.fis.configengine.entity.DocType();
        signed.setRequireApproval(1);
        var unsigned = new com.fis.configengine.entity.DocType();
        unsigned.setRequireApproval(0);
        when(types.findByCodeIgnoreCase("PNK")).thenReturn(Optional.of(signed));
        when(types.findByCodeIgnoreCase("QDNH")).thenReturn(Optional.of(unsigned));

        List<com.fis.configengine.dto.DocHeaderDto> rows = List.of(
                row(1L, "PNK", "DaDuyet", false, false),
                row(2L, "PNK", "ChoDuyet", false, false),
                row(3L, "PNK", "ChoDuyet", true, false),
                row(4L, "PNK", "DaDuyet", false, true),
                row(5L, "QDNH", "DaDuyet", false, false),
                row(6L, "PNK", "DuThao", false, false));
        Set<Long> offered = ReflectionTestUtils.invokeMethod(service, "cancelOfferedIds", rows);

        assertThat(offered).containsExactlyInAnyOrder(1L, 3L);
        verify(types, times(1)).findByCodeIgnoreCase("PNK");
    }

    private static com.fis.configengine.dto.DocHeaderDto row(Long id, String code, String status, boolean cancelPending,
                                                             boolean readOnly) {
        var dto = new com.fis.configengine.dto.DocHeaderDto();
        dto.setDocHeaderId(id);
        dto.setDocTypeCode(code);
        dto.setApprovalStatus(status);
        dto.setAllowCancelWhilePending(cancelPending);
        dto.setReadOnlyRecord(readOnly);
        return dto;
    }

    @Test
    void cancelEndpointRefusesBeforeTouchingTheDocument() {
        var workflow = mock(DocWorkflowSupport.class);
        var policy = mock(DocTypePolicyService.class);
        var start = mock(WorkflowStartService.class);
        var service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);
        var lockMock = mock(DocBranchCancelLock.class);
        ReflectionTestUtils.setField(service, "repo", repo);
        ReflectionTestUtils.setField(service, "workflow", workflow);
        ReflectionTestUtils.setField(service, "docTypePolicyService", policy);
        ReflectionTestUtils.setField(service, "workflowStartService", start);
        var guards = new DocHeaderGuards(workflow, lockMock, null, null, null, null);
        ReflectionTestUtils.setField(service, "guards", guards);
        when(repo.findByIdForUpdate(6L)).thenReturn(Optional.of(receipt));
        doThrow(new ValidationException("locked")).when(lockMock).requireNotLocked(receipt);

        assertThatThrownBy(() -> service.cancel(6L, "Sai số lượng")).isInstanceOf(ValidationException.class)
                .hasMessage("locked");
        verify(workflow, never()).requireLastSigner(anyString(), eq(6L));
        verify(repo, never()).save(any());
        assertThat(receipt.getApprovalStatus()).isEqualTo("DaDuyet");
    }
    // ---- Vòng 8 Q8: Hủy chứng từ duyệt ngoài chỉ người đã cập nhật kết quả ----

    @Test
    void externallyApprovedImportDocCanOnlyBeCancelledByTheResultUpdater() {
        DocHeader ext = DocHeader.builder().docHeaderId(7L).docNo("PNK-07").docTypeCode("PNK").direction("IMPORT")
                .approvalStatus("DaDuyet").signSubmitMode("EXTERNAL").status(1).build();
        java.util.Map<String, String> attrs = java.util.Map.of("EXT_APPROVAL_UPDATED_BY", "thukho.hn01");
        DocBranchKinds kinds = mock(DocBranchKinds.class);
        ReflectionTestUtils.setField(lock, "branchKinds", kinds);

        assertThat(lock.externalApprover(ext, attrs)).isNull();

        when(kinds.on(DocBranchKinds.Rule.CANCEL_EXTERNAL_BY_UPDATER)).thenReturn(true);
        assertThat(lock.externalApprover(ext, attrs)).isEqualTo("thukho.hn01");
        try (org.mockito.MockedStatic<com.fis.core.util.CoreUtils> core = org.mockito.Mockito.mockStatic(
                com.fis.core.util.CoreUtils.class)) {
            core.when(com.fis.core.util.CoreUtils::getUsername).thenReturn("ketoan.hn01");
            assertThatThrownBy(() -> lock.requireExternalApprover(ext, attrs)).isInstanceOf(ValidationException.class)
                    .hasMessage("businessMinutes.cancel.notExternalApprover");
            core.when(com.fis.core.util.CoreUtils::getUsername).thenReturn("THUKHO.HN01");
            org.assertj.core.api.Assertions.assertThatCode(() -> lock.requireExternalApprover(ext, attrs))
                    .doesNotThrowAnyException();
        }
        // Dữ liệu cũ chưa ghi người cập nhật, chứng từ ký trong hệ thống, chiều xuất: không giới hạn thêm
        assertThat(lock.externalApprover(ext, java.util.Map.of())).isNull();
        ext.setSignSubmitMode("INTERNAL");
        assertThat(lock.externalApprover(ext, attrs)).isNull();
        ext.setSignSubmitMode("EXTERNAL");
        ext.setDirection("EXPORT");
        assertThat(lock.externalApprover(ext, attrs)).isNull();
    }

    @Test
    void exportDocumentOfAFinishedBranchIsLockedOnlyWhenTheExportRuleIsOn() {
        // X3 30/10 (xuat-hang/0-thiet-ke-tong-quan.md §4.5): nhánh xuất đã Kết thúc chỉ xem — luật bật bằng AP_DOMAIN
        DocHeader exportDecision = DocHeader.builder().docHeaderId(2L).docNo("QDXH-CC").docTypeCode("QDXH")
                .direction("EXPORT").status(1).build();
        DocHeader order = DocHeader.builder().docHeaderId(6L).docNo("LXK-01").docTypeCode("LXK")
                .direction("EXPORT").approvalStatus("DaDuyet").status(1).build();
        when(status.appliesTo("QDXH")).thenReturn(true);
        when(repo.findActiveById(2L)).thenReturn(Optional.of(exportDecision));
        when(status.finishMark(exportDecision)).thenReturn(DocExecutionStatusService.FinishMark.ALL);

        assertThat(lock.locked(order)).isFalse();
        assertThat(lock.lockedIds(List.of(order), null)).isEmpty();

        DocBranchKinds kinds = mock(DocBranchKinds.class);
        when(kinds.on(DocBranchKinds.Rule.EXPORT_CANCEL_LOCK_AFTER_FINISH)).thenReturn(true);
        ReflectionTestUtils.setField(lock, "branchKinds", kinds);
        assertThat(lock.locked(order)).isTrue();
        assertThat(lock.lockedIds(List.of(order), null)).containsExactly(6L);
        assertThatThrownBy(() -> lock.requireNotLocked(order)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.cancel.branchFinishedExport");
        // Báo cáo kết quả lập sau Kết thúc: không khoá
        when(status.isFinishExempt("BCKQ")).thenReturn(true);
        order.setDocTypeCode("BCKQ");
        assertThat(lock.locked(order)).isFalse();
    }

    // ---- N2 30/10: chứng từ gửi QLVB ký (EXT_SYSTEM) — duyệt / từ chối / hủy làm ở QLVB (quan-ly-van-ban.md) ----

    @Test
    void documentSentToTheDocumentManagementSystemCannotBeCancelledHere() {
        var workflow = mock(DocWorkflowSupport.class);
        var policy = mock(DocTypePolicyService.class);
        var start = mock(WorkflowStartService.class);
        var configs = mock(com.fis.configengine.service.DocTypeConfigService.class);
        var messages = mock(MessageHelper.class);
        var lockMock = mock(DocBranchCancelLock.class);
        var service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);
        ReflectionTestUtils.setField(service, "repo", repo);
        ReflectionTestUtils.setField(service, "workflow", workflow);
        ReflectionTestUtils.setField(service, "docTypePolicyService", policy);
        ReflectionTestUtils.setField(service, "workflowStartService", start);
        ReflectionTestUtils.setField(service, "docTypeConfigService", configs);
        ReflectionTestUtils.setField(service, "messageHelper", messages);
        var guards = new DocHeaderGuards(workflow, lockMock, null, null, null, null);
        ReflectionTestUtils.setField(service, "guards", guards);
        when(configs.displayName("QDXH")).thenReturn("Quyết định xuất hàng");
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        DocHeader sent = DocHeader.builder().docHeaderId(9L).docNo("QDXH-09").docTypeCode("QDXH").direction("EXPORT")
                .approvalStatus("DaDuyet").signSubmitMode("EXT_SYSTEM").status(1).build();
        when(repo.findByIdForUpdate(9L)).thenReturn(Optional.of(sent));

        assertThatThrownBy(() -> service.cancel(9L, "Thử hủy")).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.cancel.extSystem");
        verify(start, never()).endByBusinessKey(anyString(), anyString(), any(), any());
        verify(repo, never()).save(any());
        assertThat(sent.getApprovalStatus()).isEqualTo("DaDuyet");

        // Cờ cho FE: khoá Hủy ở bản Đã duyệt / Chờ duyệt gửi QLVB, không tra cây; bản ký trong hệ thống vẫn theo luật nhánh
        assertThat(guards.cancelLocked(sent)).isTrue();
        sent.setApprovalStatus("ChoDuyet");
        assertThat(guards.cancelLocked(sent)).isTrue();
        sent.setApprovalStatus("TuChoi");
        assertThat(guards.cancelLocked(sent)).isFalse();
        verify(lockMock, never()).locked(any());
        sent.setApprovalStatus("DaDuyet");
        sent.setSignSubmitMode("INTERNAL");
        when(lockMock.appliesTo(sent)).thenReturn(true);
        assertThat(guards.cancelLocked(sent)).isFalse();
        verify(lockMock).locked(sent);
    }
}
