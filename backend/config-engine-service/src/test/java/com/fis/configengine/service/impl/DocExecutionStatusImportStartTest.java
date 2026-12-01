package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocAttr;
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

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Trạng thái thực hiện chiều nhập theo nút ⊕ (0-thiet-ke-tong-quan.md §4.3.1–4.3.2): QĐ Bộ (0) → QĐ Cục (1, lưới Chi cục
 * 10 và 20) → QĐ giao nhiệm vụ Chi cục 10 (2, Đã duyệt) → QĐ nhập kho (5); Phiếu nhập kho (4) gắn QĐ 2.
 */
class DocExecutionStatusImportStartTest {
    private TestExecConfig exec;

    private static final String DECISION = "DECISION";
    private static final String REPLACED = "REPLACED_DOC";
    private static final String STARTED = "EXEC_STARTED_BRANCHES";
    private static final LocalDateTime CUTOFF = LocalDateTime.parse("2026-10-29T00:00:00");

    private final Map<Long, DocHeader> headers = new HashMap<>();
    private final Map<Long, Long> parentOf = new HashMap<>();
    private final Map<Long, Long> replacedBy = new HashMap<>();
    private final Map<Long, Map<String, String>> attrs = new HashMap<>();
    private final Map<Long, Map<String, String>> fields = new HashMap<>();
    private final Map<Long, Map<String, List<Map<String, String>>>> grids = new HashMap<>();

    private DocAttrService docAttrService;
    private DocBranchScope branchScope;
    private DocExecutionStatusService service;
    private DocReplacementResolver replacement;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        DocHeaderRepository headerRepo = mock(DocHeaderRepository.class);
        DocCrossRefRepository crossRefRepo = mock(DocCrossRefRepository.class);
        DocAttrRepository attrRepo = mock(DocAttrRepository.class);
        docAttrService = mock(DocAttrService.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString())).thenAnswer(i -> i.getArgument(0));
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));

        when(headerRepo.findActiveById(anyLong())).thenAnswer(i -> Optional.ofNullable(headers.get(i.<Long>getArgument(0))));
        when(headerRepo.findById(anyLong())).thenAnswer(i -> Optional.ofNullable(headers.get(i.<Long>getArgument(0))));
        when(headerRepo.existsActiveById(anyLong())).thenAnswer(i -> headers.containsKey(i.<Long>getArgument(0)));
        when(headerRepo.findAllById(anyCollection())).thenAnswer(i -> ((Collection<Long>) i.getArgument(0)).stream()
                .map(headers::get).filter(Objects::nonNull).toList());
        when(crossRefRepo.findByDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> {
            Long parent = parentOf.get(i.<Long>getArgument(0));
            return parent == null ? List.of() : List.of(link(i.getArgument(0), parent, DECISION));
        });
        when(crossRefRepo.findByLinkDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> parentOf.entrySet()
                .stream().filter(e -> e.getValue().equals(i.<Long>getArgument(0)))
                .map(e -> link(e.getKey(), e.getValue(), DECISION)).toList());
        when(crossRefRepo.findByDocHeaderIdAndLinkType(anyLong(), eq(REPLACED))).thenAnswer(i -> replacedBy.entrySet()
                .stream().filter(e -> e.getValue().equals(i.<Long>getArgument(0)))
                .map(e -> link(e.getValue(), e.getKey(), REPLACED)).toList());
        when(crossRefRepo.findByLinkDocHeaderIdAndLinkType(anyLong(), eq(REPLACED))).thenAnswer(i -> {
            Long newer = replacedBy.get(i.<Long>getArgument(0));
            return newer == null ? List.of() : List.of(link(newer, i.getArgument(0), REPLACED));
        });
        when(attrRepo.findByDocHeaderIdAndFieldKey(anyLong(), anyString())).thenAnswer(i -> {
            String value = attrs.getOrDefault(i.<Long>getArgument(0), Map.of()).get(i.<String>getArgument(1));
            return value == null ? null : DocAttr.builder().fieldKey(i.getArgument(1)).value(value).build();
        });

        DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
        when(workflow.getAttrs(any(DocHeader.class))).thenAnswer(i ->
                fields.getOrDefault(i.<DocHeader>getArgument(0).getDocHeaderId(), Map.of()));
        when(workflow.getGridAttrs(anyLong())).thenAnswer(i -> grids.getOrDefault(i.<Long>getArgument(0), Map.of()));
        branchScope = mock(DocBranchScope.class);
        when(branchScope.branchesOf(any(DocHeader.class))).thenReturn(Set.of());
        when(branchScope.warehouseName(anyLong())).thenAnswer(i -> "Chi cục " + i.getArgument(0));

        var c = new DocExecutionCollaborators(crossRefRepo, headerRepo, workflow, branchScope);
        exec = c.exec;
        replacement = c.replacement;
        service = new DocExecutionStatusService(headerRepo, exec, attrRepo, docAttrService, messages, workflow, branchScope,
                new com.fasterxml.jackson.databind.ObjectMapper(), c.replacement, c.basisLinks, c.branchKinds,
                c.stocktakeRules);
        exec.set("doc-type-codes", "QDNH");
        exec.set("finish-exempt-doc-types", "BCKQ");
        exec.set("legacy-start-before", CUTOFF.toString());

        add(0L, "QDNH", null, "DaDuyet");
        add(1L, "QDNH", 0L, "DaDuyet");
        add(2L, "QDNH", 1L, "DaDuyet");
        add(5L, "QDNH", 2L, "DaDuyet");
        add(4L, "PNK", 2L, "DaDuyet");
        headers.get(4L).setCreatedAt(CUTOFF.plusHours(1));
        grid(1L, 10L, 20L);
        when(branchScope.branchesOf(headers.get(2L))).thenReturn(Set.of(10L));
        when(branchScope.branchesOf(headers.get(5L))).thenReturn(Set.of(10L));
        when(branchScope.branchesOf(headers.get(4L))).thenReturn(Set.of(10L));
    }

    private static DocCrossRef link(Long from, Long to, String type) {
        return DocCrossRef.builder().docHeaderId(from).linkDocHeaderId(to).linkType(type).build();
    }

    private void add(Long id, String docType, Long parent, String approval) {
        headers.put(id, DocHeader.builder().docHeaderId(id).docTypeCode(docType).docNo(docType + "-" + id)
                .direction("IMPORT").approvalStatus(approval).status(1).build());
        if (parent != null) {
            parentOf.put(id, parent);
        }
    }

    private void grid(Long id, Long... branchIds) {
        List<Map<String, String>> rows = java.util.Arrays.stream(branchIds)
                .map(b -> Map.of(DocBranchScope.BRANCH_COL, String.valueOf(b))).toList();
        Map<String, List<Map<String, String>>> g = Map.of("ALLOCATION", rows);
        grids.put(id, g);
        when(branchScope.branchGridIds(g)).thenReturn(new LinkedHashSet<>(List.of(branchIds)));
    }

    private String status(Long id) {
        return service.statusOf(headers.get(id));
    }

    @Test
    void officialLetterOfTheCucCannotStartABranchInAProcessWhereItBuildsNoTree() {
        String cv = DocBranchKindsRootLimitAndKindGroupTest.CV;
        fields.put(1L, Map.of("DECISION_KIND", cv));
        List<String[]> rows = new java.util.ArrayList<>();
        rows.add(new String[]{"IMPORT_BRANCH_ROOT_LIMITED_KIND", "NHAP_LTM_DTHAU", cv});
        org.springframework.test.util.ReflectionTestUtils.setField(service, "branchKinds",
                DocBranchKindsRootLimitAndKindGroupTest.kindsOf(rows));
        when(branchScope.branchGridIds(grids.get(1L))).thenReturn(new LinkedHashSet<>(List.of(10L, 20L)));
        Set<Long> branches = Set.of(10L, 20L);

        DocHeader other = headers.get(1L);
        other.setProcessKey("NHAP_LTM_KHAC");
        assertThatThrownBy(() -> service.startBranch(other, 10L, branches))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.execution.start.invalidBranch");
        verify(docAttrService, never()).upsertAttrs(eq(1L), any());

        other.setProcessKey("NHAP_LTM_DTHAU");
        service.startBranch(other, 10L, branches);
        verify(docAttrService).upsertAttrs(1L, Map.of(STARTED, "10"));
    }

    @Test
    void approvedOpeningDecisionAndNewDocumentsDoNotStartTheBranch() {
        assertThat(status(2L)).isEqualTo("ChuaThucHien");
        assertThat(status(1L)).isEqualTo("ChuaThucHien");
        assertThat(status(0L)).isEqualTo("ChuaThucHien");
    }

    @Test
    void confirmedStartPutsTheWholeChainInProgress() {
        attrs.put(1L, Map.of(STARTED, "10"));

        assertThat(status(1L)).isEqualTo("DangThucHien");
        assertThat(status(2L)).isEqualTo("DangThucHien");
        // QĐ nhập kho dưới QĐ giao nhiệm vụ: theo dấu Bắt đầu trên QĐ Cục (tổ tiên gần nhất có dấu)
        assertThat(status(5L)).isEqualTo("DangThucHien");
        assertThat(status(0L)).isEqualTo("DangThucHien");
    }

    @Test
    void unissuedReplacementOnRunningBranchIsStillEditable() {
        // Bản thay thế Dự thảo ghép vào nhánh đang chạy (DOC 7047): cây theo nhánh, bản ghi và luật Sửa là Chưa thực hiện
        attrs.put(1L, Map.of(STARTED, "10"));
        headers.get(2L).setApprovalStatus("DuThao");

        assertThat(status(2L)).isEqualTo("DangThucHien");
        assertThat(service.recordStatusOf(headers.get(2L))).isEqualTo("ChuaThucHien");
        service.requireNotStarted(headers.get(2L));

        DocHeader approved = headers.get(2L);
        approved.setApprovalStatus("DaDuyet");
        assertThat(service.recordStatusOf(approved)).isEqualTo("DangThucHien");
        assertThatThrownBy(() -> service.requireNotStarted(approved))
                .isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.editLocked");
    }

    @Test
    void startOfAnotherBranchDoesNotStartThisBranchDecision() {
        attrs.put(1L, Map.of(STARTED, "20"));

        assertThat(status(1L)).isEqualTo("DangThucHien");
        assertThat(status(2L)).isEqualTo("ChuaThucHien");
    }

    @Test
    void documentCreatedBeforeTheCutoffStillCountsAsStarted() {
        headers.get(4L).setCreatedAt(CUTOFF.minusDays(1));

        assertThat(status(2L)).isEqualTo("DangThucHien");
        assertThat(status(1L)).isEqualTo("DangThucHien");
        assertThat(service.legacyStarted(headers.get(4L))).isTrue();
        assertThat(service.legacyStarted(headers.get(2L))).isFalse();
    }

    @Test
    void selfBranchStartRequiresApprovedDecisionAndItsOwnBranch() {
        add(7L, "QDNH", null, "DuThao");
        DocHeader decision = headers.get(7L);

        assertThatThrownBy(() -> service.startSelfBranch(decision, 10L, 10L))
                .isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.start.selfNotApproved");
        headers.get(7L).setApprovalStatus("DaDuyet");
        assertThatThrownBy(() -> service.startSelfBranch(decision, 20L, 10L))
                .isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.start.invalidBranch");
        verify(docAttrService, never()).upsertAttrs(anyLong(), any());

        service.startSelfBranch(headers.get(7L), 10L, 10L);
        verify(docAttrService).upsertAttrs(7L, Map.of(STARTED, "10"));
        attrs.put(7L, Map.of(STARTED, "10"));
        assertThat(status(7L)).isEqualTo("DangThucHien");
    }

    @Test
    void branchOfTheOldCucDecisionCannotBeStartedOrFinishedOnTheReplacement() {
        add(8L, "QDNH", 0L, "DaDuyet");
        replacedBy.put(1L, 8L);
        grid(8L, 10L, 30L);
        DocHeader newest = headers.get(8L);
        Set<Long> branches = Set.of(10L, 30L);

        assertThatThrownBy(() -> service.startBranch(newest, 10L, branches))
                .isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.start.continuesOnOlder");
        assertThat(service.startBlockedReason(headers.get(8L), 10L))
                .isEqualTo("businessMinutes.execution.start.continuesOnOlder");
        assertThatThrownBy(() -> service.requireBranchFinishable(newest, 10L, branches))
                .isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.start.continuesOnOlder");

        service.startBranch(headers.get(8L), 30L, Set.of(10L, 30L));
        verify(docAttrService).upsertAttrs(8L, Map.of(STARTED, "30"));
        // Bản cũ vẫn hiệu lực: Chi cục 10 bắt đầu trên chính nó
        service.startBranch(headers.get(1L), 10L, Set.of(10L, 20L));
        verify(docAttrService).upsertAttrs(1L, Map.of(STARTED, "10"));
    }

    @Test
    void stocktakeBranchCannotFinishWhileAMinutesIsNotApproved() {
        fields.put(1L, Map.of("DECISION_KIND", "QĐ kiểm kê từ Cục"));
        attrs.put(1L, Map.of(STARTED, "10"));
        add(9L, "BBKK", 1L, "DuThao");
        when(branchScope.branchesOf(headers.get(9L))).thenReturn(Set.of(10L));

        DocHeader root = headers.get(1L);
        Set<Long> branches = Set.of(10L, 20L);
        assertThatThrownBy(() -> service.requireBranchFinishable(root, 10L, branches))
                .isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.stocktakeReport.minutesNotApproved");

        headers.get(9L).setApprovalStatus("DaHuy");
        service.requireBranchFinishable(headers.get(1L), 10L, Set.of(10L, 20L));
    }

    @Test
    void approvedStocktakeWithDifferenceStillNeedsTheResolutionDecision() {
        fields.put(1L, Map.of("DECISION_KIND", "QĐ kiểm kê từ Cục"));
        attrs.put(1L, Map.of(STARTED, "10"));
        add(9L, "BBKK", 1L, "DaDuyet");
        when(branchScope.branchesOf(headers.get(9L))).thenReturn(Set.of(10L));
        grids.put(9L, Map.of("STOCKTAKE_RESULT", List.of(Map.of("ACTUAL_QTY", "9", "BOOK_QTY", "10"))));

        DocHeader root = headers.get(1L);
        Set<Long> branches = Set.of(10L, 20L);
        assertThatThrownBy(() -> service.requireBranchFinishable(root, 10L, branches))
                .isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.finish.stocktakeUnresolved");
    }

    /** Chỉ tiêu đối chiếu khi Kết thúc lấy theo QĐ Cục mới nhất Đã duyệt có Chi cục (BA chốt vòng 7). */
    @Test
    void quotaSourceIsTheNewestApprovedVersionListingTheBranch() {
        add(8L, "QDNH", 0L, "DaDuyet");
        add(11L, "QDNH", 0L, "DuThao");
        replacedBy.put(1L, 8L);
        replacedBy.put(8L, 11L);
        grid(8L, 10L, 30L);
        grid(11L, 10L);

        assertThat(replacement.newestVersionWithBranch(headers.get(1L), 10L).getDocHeaderId()).isEqualTo(8L);
        assertThat(replacement.newestVersionWithBranch(headers.get(1L), 20L).getDocHeaderId()).isEqualTo(1L);
        assertThat(replacement.successors(1L)).extracting(DocHeader::getDocHeaderId).containsExactly(8L, 11L);
    }

    /** Bản cũ đã Hết hiệu lực (dữ liệu trước chốt vòng 6) không giữ nhánh — Chi cục làm tiếp trên bản thay thế. */
    @Test
    void expiredOldCucDecisionDoesNotHoldTheBranch() {
        add(8L, "QDNH", 0L, "DaDuyet");
        replacedBy.put(1L, 8L);
        grid(8L, 10L, 30L);
        headers.get(1L).setApprovalStatus("HetHieuLuc");

        assertThat(service.continuedOnOlderReason(headers.get(8L), 10L)).isNull();
        service.startBranch(headers.get(8L), 10L, Set.of(10L, 30L));
        verify(docAttrService).upsertAttrs(8L, Map.of(STARTED, "10"));
    }
}
