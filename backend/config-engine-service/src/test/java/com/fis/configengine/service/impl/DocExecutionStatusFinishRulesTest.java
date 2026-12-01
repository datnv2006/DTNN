package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Luật Kết thúc nhập hàng vòng 8–9 bật theo AP_DOMAIN {@code IMPORT_BRANCH_RULE}: còn Dự thảo, còn Nhập hàng vào kho Đang
 * nhập, nhà kho kiểm kê chưa có BC Đã duyệt ⇒ chặn. Luật tắt và chiều xuất giữ hành vi cũ.
 */
class DocExecutionStatusFinishRulesTest {
    private TestExecConfig exec;

    private static final String DECISION = "DECISION";
    private final Map<Long, DocHeader> headers = new HashMap<>();
    private final Map<Long, Long> parentOf = new HashMap<>();
    private final Map<Long, Map<String, String>> fields = new HashMap<>();

    private DocAttrService docAttrService;
    private MessageHelper messageHelper;
    private DocBranchKinds kinds;
    private DocSerialProgress serialProgress;
    private DocBranchScope branchScope;
    private DocExecutionStatusService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        DocCrossRefRepository crossRefRepo = mock(DocCrossRefRepository.class);
        DocHeaderRepository headerRepo = mock(DocHeaderRepository.class);
        DocTypeRepository typeRepo = mock(DocTypeRepository.class);
        docAttrService = mock(DocAttrService.class);
        messageHelper = mock(MessageHelper.class);
        kinds = mock(DocBranchKinds.class);
        serialProgress = mock(DocSerialProgress.class);
        when(messageHelper.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        when(crossRefRepo.findByLinkDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> parentOf.entrySet()
                .stream().filter(e -> e.getValue().equals(i.<Long>getArgument(0)))
                .map(e -> DocCrossRef.builder().docHeaderId(e.getKey()).linkDocHeaderId(e.getValue()).linkType(DECISION)
                        .build()).toList());
        when(headerRepo.findAllById(anyCollection())).thenAnswer(i -> ((Collection<Long>) i.getArgument(0)).stream()
                .map(headers::get).filter(Objects::nonNull).toList());
        when(headerRepo.findById(anyLong())).thenAnswer(i -> Optional.ofNullable(headers.get(i.<Long>getArgument(0))));
        when(typeRepo.findByCodeIgnoreCase(anyString())).thenAnswer(i -> Optional.of(DocType.builder()
                .requireApproval("NOAPPROVAL".equals(i.getArgument(0)) ? 0 : 1).build()));
        when(serialProgress.appliesTo(anyString())).thenAnswer(i -> "NHVK".equals(i.getArgument(0)));

        var workflow = mock(DocWorkflowSupport.class);
        when(workflow.getAttrs(any(DocHeader.class))).thenAnswer(i ->
                fields.getOrDefault(i.<DocHeader>getArgument(0).getDocHeaderId(), Map.of()));
        branchScope = mock(DocBranchScope.class);
        when(branchScope.warehouseName(102L)).thenReturn("Nhà kho B");
        var c = new DocExecutionCollaborators(crossRefRepo, headerRepo, workflow, branchScope);
        exec = c.exec;
        service = new DocExecutionStatusService(headerRepo, exec, mock(DocAttrRepository.class), docAttrService,
                messageHelper, workflow, branchScope, new com.fasterxml.jackson.databind.ObjectMapper(),
                c.replacement, c.basisLinks, kinds, c.stocktakeRules);
        exec.set("doc-type-codes", "QDNH,QDXH");
        exec.set("finish-exempt-doc-types", "BCKQ");
        ReflectionTestUtils.setField(service, "serialProgress", serialProgress);
        ReflectionTestUtils.setField(service, "docTypeRepository", typeRepo);

        add(1L, "QDNH", "QD-1", "IMPORT", null, null);
    }

    private void add(Long id, String docType, String docNo, String direction, String approvalStatus, Long parent) {
        headers.put(id, DocHeader.builder().docHeaderId(id).docTypeCode(docType).docNo(docNo).direction(direction)
                .approvalStatus(approvalStatus).status(1).build());
        if (parent != null) {
            parentOf.put(id, parent);
        }
    }

    private void addDoc(Long id, String docType, String approvalStatus) {
        add(id, docType, docType + "-" + id, "IMPORT", approvalStatus, 1L);
    }

    @Test
    void draftDocumentBlocksImportFinishOnlyWhenTheRuleIsOn() {
        addDoc(2L, "PNK", "DaDuyet");
        addDoc(3L, "BBGN", "DuThao");

        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();

        when(kinds.on(DocBranchKinds.Rule.FINISH_BLOCK_DRAFT)).thenReturn(true);
        DocHeader head = headers.get(1L);
        assertThatThrownBy(() -> service.finish(head)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.finish.draftDocs");
        verify(messageHelper).getMessage("businessMinutes.execution.finish.draftDocs", "1", "BBGN-3");
    }

    @Test
    void requireFinishableRunsTheSameChecksWithoutWritingTheFinishMark() {
        addDoc(2L, "PNK", "DaDuyet");
        addDoc(3L, "BBGN", "DuThao");
        when(kinds.on(DocBranchKinds.Rule.FINISH_BLOCK_DRAFT)).thenReturn(true);

        DocHeader head = headers.get(1L);
        assertThatThrownBy(() -> service.requireFinishable(head)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.finish.draftDocs");
        headers.get(3L).setApprovalStatus("DaDuyet");
        assertThatCode(() -> service.requireFinishable(headers.get(1L))).doesNotThrowAnyException();
        assertThat(headers.get(1L).getCompletedAt()).isNull();
    }

    @Test
    void draftsWithoutApprovalFlowSerialEntriesAndAfterFinishDocsAreNotCountedAsDrafts() {
        when(kinds.on(DocBranchKinds.Rule.FINISH_BLOCK_DRAFT)).thenReturn(true);
        addDoc(2L, "PNK", "DaDuyet");
        addDoc(3L, "NHVK", "DuThao");
        addDoc(4L, "NOAPPROVAL", "DuThao");
        addDoc(5L, "BCKQ", "DuThao");

        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();
    }

    @Test
    void exportFinishIgnoresTheImportDraftRule() {
        when(kinds.on(any())).thenReturn(true);
        add(1L, "QDXH", "QDX-1", "EXPORT", null, null);
        add(2L, "PXK", "PXK-2", "EXPORT", "DaDuyet", 1L);
        add(3L, "LXK", "LXK-3", "EXPORT", "DuThao", 1L);

        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();
    }

    @Test
    void serialEntryInProgressBlocksFinish() {
        addDoc(2L, "PNK", "DaDuyet");
        addDoc(3L, "NHVK", "DuThao");
        when(serialProgress.statusOf(headers.get(3L))).thenReturn(DocSerialProgress.IN_PROGRESS);

        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();

        when(kinds.on(DocBranchKinds.Rule.FINISH_BLOCK_SERIAL_IN_PROGRESS)).thenReturn(true);
        DocHeader head = headers.get(1L);
        assertThatThrownBy(() -> service.finish(head)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.finish.serialInProgress");

        when(serialProgress.statusOf(headers.get(3L))).thenReturn(DocSerialProgress.COMPLETED);
        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();
    }

    @Test
    void everyStorehouseWithApprovedMinutesNeedsAnApprovedStocktakeReport() {
        fields.put(1L, Map.of("DECISION_KIND", "QĐ kiểm kê định kỳ/đột xuất"));
        addDoc(2L, "BBKK", "DaDuyet");
        fields.put(2L, Map.of("STOREHOUSE_ID", "101"));
        addDoc(3L, "BBKK", "DaDuyet");
        fields.put(3L, Map.of("STOREHOUSE_ID", "102"));
        addDoc(4L, "BCKK_KCL", "DaDuyet");
        fields.put(4L, Map.of("STOREHOUSE_ID", "101"));
        addDoc(5L, "BCKK_DXXL", "TuChoi");
        fields.put(5L, Map.of("STOREHOUSE_ID", "102"));

        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();

        when(kinds.on(DocBranchKinds.Rule.FINISH_REQUIRE_STOCKTAKE_REPORT)).thenReturn(true);
        DocHeader head = headers.get(1L);
        assertThatThrownBy(() -> service.finish(head)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.finish.stocktakeReportMissing");
        verify(messageHelper).getMessage("businessMinutes.execution.finish.stocktakeReportMissing", "Nhà kho B");

        headers.get(5L).setApprovalStatus("DaDuyet");
        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();
    }

    @Test
    void stocktakeReportRuleDoesNotTouchNonStocktakeBranches() {
        when(kinds.on(any())).thenReturn(true);
        addDoc(2L, "PNK", "DaDuyet");

        assertThatCode(() -> service.finish(headers.get(1L))).doesNotThrowAnyException();
    }

    @Test
    void transferRootedHeadNeedsAnApprovedOpeningDocumentOfTheConfiguredKind() {
        String gnv = "Quyết định giao nhiệm vụ nhập hàng cho các điểm kho";
        headers.get(1L).setApprovalStatus("DaDuyet");
        headers.get(1L).setProcessKey("NHAP_VT_DCNB");
        fields.put(1L, Map.of("DECISION_KIND", "QĐ điều chuyển nội bộ Chi cục"));
        when(kinds.opening("NHAP_VT_DCNB")).thenReturn(java.util.Set.of(gnv));
        when(kinds.issuedBy(any(), eq(10L), any())).thenReturn(true);

        DocHeader head = headers.get(1L);
        assertThatThrownBy(() -> service.startSelfBranch(head, 10L, 10L))
                .isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.start.openingMissing");

        add(2L, "QDNH", "GNV-2", "IMPORT", "DaDuyet", 1L);
        fields.put(2L, Map.of("DECISION_KIND", gnv));
        assertThatCode(() -> service.startSelfBranch(headers.get(1L), 10L, 10L)).doesNotThrowAnyException();
        verify(docAttrService).upsertAttrs(1L, Map.of("EXEC_STARTED_BRANCHES", "10"));
    }

    @Test
    void selfRootedHeadOfTheOpeningKindStartsAsBefore() {
        headers.get(1L).setApprovalStatus("DaDuyet");
        headers.get(1L).setProcessKey("NHAP_LTM_DCNB");
        fields.put(1L, Map.of("DECISION_KIND", "QĐ điều chuyển nội bộ Chi cục"));
        when(kinds.opening("NHAP_LTM_DCNB")).thenReturn(java.util.Set.of("QĐ điều chuyển nội bộ Chi cục"));

        assertThatCode(() -> service.startSelfBranch(headers.get(1L), 10L, 10L)).doesNotThrowAnyException();
        assertThatCode(() -> service.selfStartBlockedReason(headers.get(1L), 10L)).doesNotThrowAnyException();
    }

    @Test
    void systemAttrOfExternalApproverCannotBeWrittenByClient() {
        assertThatCode(() -> service.stripSystemAttrs(Map.of("EXT_APPROVAL_UPDATED_BY", "x")))
                .doesNotThrowAnyException();
        org.assertj.core.api.Assertions.assertThat(service.stripSystemAttrs(
                new HashMap<>(Map.of("EXT_APPROVAL_UPDATED_BY", "x", "NOTE", "y")))).containsOnlyKeys("NOTE");
    }
}
