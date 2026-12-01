package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Kết thúc xuất hàng: còn chứng từ Chờ duyệt trong nhánh thì bị chặn (trừ loại lập sau mốc kết thúc — Báo cáo kết quả);
 * chiều nhập cũng chặn chứng từ đang duyệt. Quyết định gốc (1) đã có chứng từ liên kết DECISION nên đang ở trạng thái Đang thực hiện.
 */
class DocExecutionStatusServiceFinishTest {
    private TestExecConfig exec;

    private static final String DECISION = "DECISION";
    private static final String PENDING_KEY = "businessMinutes.execution.finish.pendingDocs";

    private final Map<Long, DocHeader> headers = new HashMap<>();
    /** con → cha (liên kết DECISION). */
    private final Map<Long, Long> parentOf = new HashMap<>();

    private DocAttrService docAttrService;
    private MessageHelper messageHelper;
    private DocExecutionStatusService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        DocCrossRefRepository crossRefRepo = mock(DocCrossRefRepository.class);
        DocHeaderRepository headerRepo = mock(DocHeaderRepository.class);
        docAttrService = mock(DocAttrService.class);
        messageHelper = mock(MessageHelper.class);

        when(crossRefRepo.findByLinkDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> parentOf.entrySet().stream()
                .filter(e -> e.getValue().equals(i.<Long>getArgument(0)))
                .map(e -> DocCrossRef.builder().docHeaderId(e.getKey()).linkDocHeaderId(e.getValue()).linkType(DECISION).build())
                .toList());
        when(headerRepo.findAllById(anyCollection())).thenAnswer(i -> ((Collection<Long>) i.getArgument(0)).stream()
                .map(headers::get).filter(Objects::nonNull).toList());

        var workflow = mock(DocWorkflowSupport.class);
        var branchScope = mock(DocBranchScope.class);
        var c = new DocExecutionCollaborators(crossRefRepo, headerRepo, workflow, branchScope);
        exec = c.exec;
        service = new DocExecutionStatusService(headerRepo, exec, mock(DocAttrRepository.class), docAttrService,
                messageHelper, workflow, branchScope, new com.fasterxml.jackson.databind.ObjectMapper(),
                c.replacement, c.basisLinks, c.branchKinds, c.stocktakeRules);
        exec.set("doc-type-codes", "QDXH");
        exec.set("finish-exempt-doc-types", "BCKQ");

        add(1L, "QDXH", "QD-1", "EXPORT", null, 1, null);
    }

    private void add(Long id, String docType, String docNo, String direction, String approvalStatus, Integer status, Long parent) {
        headers.put(id, DocHeader.builder().docHeaderId(id).docTypeCode(docType).docNo(docNo).direction(direction)
                .approvalStatus(approvalStatus).status(status).build());
        if (parent != null) {
            parentOf.put(id, parent);
        }
    }

    private void addDoc(Long id, String docType, String approvalStatus) {
        add(id, docType, docType + "-" + id, "EXPORT", approvalStatus, 1, 1L);
    }

    @Test
    void finishIsBlockedWhileDocumentsAreAwaitingApproval() {
        addDoc(2L, "PXK", "ChoDuyet");
        addDoc(3L, "LXK", "DuThao");
        addDoc(4L, "BBHD", "ChoDuyet");
        DocHeader decision = headers.get(1L);

        assertThatThrownBy(() -> service.finish(decision)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage(PENDING_KEY, "2", "PXK-2, BBHD-4");
        verify(docAttrService, never()).upsertAttrs(anyLong(), any());
    }

    @Test
    void multiLevelPendingStatusAlsoBlocksFinish() {
        // Mã nhiều cấp (ChoDuyetKTV…) vẫn là Chờ duyệt — khớp cách FE quy mã
        addDoc(2L, "PXK", "ChoDuyetKTV");
        DocHeader decision = headers.get(1L);

        assertThatThrownBy(() -> service.finish(decision)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage(PENDING_KEY, "1", "PXK-2");
    }

    @Test
    void resultReportAwaitingApprovalDoesNotBlockFinish() {
        addDoc(2L, "PXK", "DaDuyet");
        addDoc(3L, "BCKQ", "ChoDuyet");

        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();

        verify(docAttrService).upsertAttrs(eq(1L), argThat(m -> m.containsKey("EXEC_FINISHED_AT")));
    }

    @Test
    void finishSetsCompletedAtSameMomentAsFinishedAtAttr() {
        addDoc(2L, "PXK", "DaDuyet");

        service.finish(headers.get(1L));

        assertThat(headers.get(1L).getCompletedAt()).isNotNull();
        verify(docAttrService).upsertAttrs(eq(1L), argThat(m ->
                headers.get(1L).getCompletedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME).equals(m.get("EXEC_FINISHED_AT"))));
    }

    @Test
    void draftAndRejectedDocumentsDoNotBlockFinish() {
        addDoc(2L, "PXK", "DuThao");
        addDoc(3L, "LXK", "TuChoi");

        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();
    }

    @Test
    void pendingDocumentUnderChildDecisionBlocksFinish() {
        add(5L, "QDXH", "QD-5", "EXPORT", null, 1, 1L);
        add(6L, "PXK", "PXK-6", "EXPORT", "ChoDuyet", 1, 5L);
        DocHeader decision = headers.get(1L);

        assertThatThrownBy(() -> service.finish(decision)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage(PENDING_KEY, "1", "PXK-6");
    }

    @Test
    void pendingImportVoucherBlocksFinish() {
        // Chiều nhập cũng chặn khi còn chứng từ Chờ duyệt (chốt 19/10)
        exec.set("doc-type-codes", "QDNH");
        add(1L, "QDNH", "QD-1", "IMPORT", null, 1, null);
        add(2L, "PNK", "PNK-2", "IMPORT", "ChoDuyet", 1, 1L);
        DocHeader decision = headers.get(1L);

        assertThatThrownBy(() -> service.finish(decision)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage(PENDING_KEY, "1", "PNK-2");
        verify(docAttrService, never()).upsertAttrs(anyLong(), any());
    }

    @Test
    void importResultReportDoesNotBlockFinish() {
        exec.set("doc-type-codes", "QDNH");
        add(1L, "QDNH", "QD-1", "IMPORT", null, 1, null);
        add(2L, "PNK", "PNK-2", "IMPORT", "DaDuyet", 1, 1L);
        add(3L, "BCKQ", "BCKQ-3", "IMPORT", "ChoDuyet", 1, 1L);

        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();
        verify(docAttrService).upsertAttrs(eq(1L), argThat(m -> m.containsKey("EXEC_FINISHED_AT")));
    }

    @Test
    void inactivePendingDocumentIsIgnored() {
        add(2L, "PXK", "PXK-2", "EXPORT", "ChoDuyet", 0, 1L);
        addDoc(3L, "LXK", "DaDuyet");

        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();
    }

    @Test
    void finishWithoutAnyDocumentIsRejectedAsNotInProgress() {
        parentOf.clear();
        headers.keySet().removeIf(id -> id != 1L);
        DocHeader decision = headers.get(1L);

        assertThatThrownBy(() -> service.finish(decision)).isInstanceOf(ValidationException.class);

        verify(docAttrService, never()).upsertAttrs(anyLong(), any());
        assertThat(headers.get(1L).getCompletedAt()).isNull();
    }
}
