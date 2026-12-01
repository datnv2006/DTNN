package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocDecisionTreeDto;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Mô hình "Quyết định cấp Chi cục là một nhánh" (Quyết định xuất hàng): QĐ Cục (1) → hai QĐ Chi cục (2, 3);
 * Lệnh xuất kho (4) gắn thẳng vào QĐ Chi cục 2 bằng liên kết DECISION.
 */
class DocDecisionTreeServiceBranchLevelTest {
    private TestExecConfig exec;

    private static final String DECISION = "DECISION";

    private final Map<Long, DocHeader> headers = new HashMap<>();
    private final Map<Long, Map<String, String>> attrs = new HashMap<>();
    /** con → cha (liên kết DECISION). */
    private final Map<Long, Long> parentOf = new HashMap<>();
    /** bản mới → bản cũ (liên kết REPLACED_DOC). */
    private final Map<Long, Long> replaces = new HashMap<>();
    private DocExecutionCollaborators collaborators;

    private DocHeaderRepository headerRepo;
    private DocCrossRefRepository crossRefRepo;
    private DocWorkflowSupport workflow;
    private DocBranchScope branchScope;
    private DocExecutionStatusService executionStatus;
    private DocDecisionTreeService service;

    @BeforeEach
    void setUp() {
        headerRepo = mock(DocHeaderRepository.class);
        crossRefRepo = mock(DocCrossRefRepository.class);
        workflow = mock(DocWorkflowSupport.class);
        branchScope = mock(DocBranchScope.class);
        executionStatus = mock(DocExecutionStatusService.class);

        add(1L, "QDXH", "QD-CUC", "CUC", null);
        add(2L, "QDXH", "QD-CC-1", "CHI_CUC", 1L);
        add(3L, "QDXH", "QD-CC-2", "CHI_CUC", 1L);
        add(4L, "LXK", "LXK-01", null, 2L);

        when(headerRepo.findActiveById(anyLong())).thenAnswer(i -> Optional.ofNullable(headers.get(i.<Long>getArgument(0))));
        // DocBasisLinks.parentIds chỉ tin liên kết khi cha còn hiệu lực
        when(headerRepo.existsActiveById(anyLong())).thenAnswer(i -> headers.containsKey(i.<Long>getArgument(0)));
        when(headerRepo.findAllById(anyCollection())).thenAnswer(i -> ((Iterable<Long>) i.getArgument(0)) == null ? List.of()
                : java.util.stream.StreamSupport.stream(((Iterable<Long>) i.getArgument(0)).spliterator(), false)
                        .map(headers::get).toList());
        when(crossRefRepo.findByDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> {
            Long parent = parentOf.get(i.<Long>getArgument(0));
            return parent == null ? List.of() : List.of(DocCrossRef.builder().docHeaderId(i.<Long>getArgument(0))
                    .linkDocHeaderId(parent).linkType(DECISION).build());
        });
        when(crossRefRepo.findByLinkDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> parentOf.entrySet().stream()
                .filter(e -> e.getValue().equals(i.<Long>getArgument(0)))
                .map(e -> DocCrossRef.builder().docHeaderId(e.getKey()).linkDocHeaderId(e.getValue()).linkType(DECISION).build())
                .toList());

        when(executionStatus.appliesTo(anyString())).thenAnswer(i -> "QDXH".equals(i.<String>getArgument(0)));
        when(executionStatus.statusOf(any())).thenReturn("ChuaThucHien");
        when(workflow.getAttrs(any(DocHeader.class))).thenAnswer(i -> attrs.getOrDefault(
                i.<DocHeader>getArgument(0).getDocHeaderId(), Map.of()));
        when(workflow.getGridAttrs(anyLong())).thenReturn(Map.of());
        when(branchScope.gridValues(any(), anyString())).thenReturn(Set.of());
        when(branchScope.branchesOf(any(DocHeader.class))).thenReturn(Set.of());
        when(branchScope.firstBranchAncestor(any())).thenReturn(null);
        when(branchScope.syncWarehouses(any())).thenReturn(List.of());

        when(crossRefRepo.findByDocHeaderIdAndLinkType(anyLong(), eq("REPLACED_DOC"))).thenAnswer(i -> {
            Long old = replaces.get(i.<Long>getArgument(0));
            return old == null ? List.of() : List.of(DocCrossRef.builder().docHeaderId(i.<Long>getArgument(0))
                    .linkDocHeaderId(old).linkType("REPLACED_DOC").build());
        });
        when(crossRefRepo.findByLinkDocHeaderIdAndLinkType(anyLong(), eq("REPLACED_DOC"))).thenAnswer(i -> replaces.entrySet()
                .stream().filter(e -> e.getValue().equals(i.<Long>getArgument(0)))
                .map(e -> DocCrossRef.builder().docHeaderId(e.getKey()).linkDocHeaderId(e.getValue()).linkType("REPLACED_DOC")
                        .build())
                .toList());

        var c = new DocExecutionCollaborators(crossRefRepo, headerRepo, workflow, branchScope);
        collaborators = c;
        exec = c.exec;
        service = new DocDecisionTreeService(headerRepo, exec, crossRefRepo, mock(WarehouseRepository.class), workflow,
                executionStatus, branchScope, c.replacement, c.basisLinks, c.branchKinds, c.stocktakeRules,
                c.serialProgress);
        exec.set("branch-level-field", "ORG_LEVEL");
        exec.set("branch-level-values", "CHI_CUC");
    }

    private void add(Long id, String docType, String docNo, String level, Long parent) {
        headers.put(id, DocHeader.builder().docHeaderId(id).docTypeCode(docType).docNo(docNo).status(1)
                .direction("EXPORT").build());
        attrs.put(id, level == null ? Map.of() : Map.of("ORG_LEVEL", level));
        if (parent != null) {
            parentOf.put(id, parent);
        }
    }

    /** QĐ Chi cục 5 thay thế QĐ Chi cục 2 (cùng QĐ Cục); cả hai Đã duyệt; loại QDXH giữ Đã duyệt khi bị thay thế. */
    private void replaceBranchTwoWithFive() {
        ReflectionTestUtils.setField(collaborators.replacement, "exec", exec);
        exec.set("replacement.keep-approved-doc-types", "QDXH");
        headers.values().forEach(h -> h.setApprovalStatus("DaDuyet"));
        add(5L, "QDXH", "QD-CC-1-TT", "CHI_CUC", 1L);
        headers.get(5L).setApprovalStatus("DaDuyet");
        replaces.put(5L, 2L);
        add(6L, "PXK", "PXK-02", null, 5L);
    }

    @Test
    void replacedExportBranchDecisionMovesNodeToNewVersionWithoutSecondBranch() {
        replaceBranchTwoWithFive();

        DocDecisionTreeDto tree = service.build(headers.get(1L));

        // BR9c: không mọc nhánh thứ 2 — node là văn bản mới, chứng từ của bản cũ (LXK-01) vẫn thuộc nhánh
        assertThat(tree.getBranches()).extracting(b -> b.getDecisions().get(0).getDocNo())
                .containsExactly("QD-CC-2", "QD-CC-1-TT");
        DocDecisionTreeDto.Branch replaced = tree.getBranches().get(1);
        assertThat(replaced.getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("QD-CC-1-TT");
        assertThat(replaced.getStartDocHeaderId()).isEqualTo(5L);
        assertThat(replaced.getDocs()).extracting(DocDecisionTreeDto.Doc::getDocNo).containsExactly("LXK-01", "PXK-02");
        assertThat(collaborators.replacement.isSuperseded(headers.get(2L))).isTrue();
        assertThat(headers.get(2L).getApprovalStatus()).isEqualTo("DaDuyet");
    }

    @Test
    void importReplacedDecisionKeepsApprovedAndIsRetiredExceptBranchRoot() {
        // md nhập 30/10/2026: bản bị thay thế giữ Đã duyệt (đã bị thay thế) — trừ QĐ sinh nhánh (lưới Chi cục) là gốc ngang cấp
        replaceBranchTwoWithFive();
        headers.get(2L).setDirection("IMPORT");
        headers.get(5L).setDirection("IMPORT");

        assertThat(collaborators.replacement.isSuperseded(headers.get(2L))).isTrue();
        assertThat(collaborators.replacement.isRetired(headers.get(2L))).isTrue();
        assertThat(collaborators.replacement.isRetired(headers.get(5L))).isFalse();

        Map<String, List<Map<String, String>>> grid = Map.of("ALLOCATION", List.of(Map.of("BRANCH_UNIT_ID", "3")));
        when(workflow.getGridAttrs(2L)).thenReturn(grid);
        when(branchScope.branchGridIds(grid)).thenReturn(Set.of(3L));
        assertThat(collaborators.replacement.isSuperseded(headers.get(2L))).isFalse();
        assertThat(collaborators.replacement.isRetired(headers.get(2L))).isFalse();
    }

    @Test
    void listMarksReplacedDecisionIncludingImportPeerRootButNotDraftReplacementOrOtherTypes() {
        // quan-ly-van-ban.md:30, 212: danh sách Quản lý văn bản đánh dấu "đã bị thay thế" mọi bản Đã duyệt đã có bản thay thế Đã duyệt
        replaceBranchTwoWithFive();
        assertThat(collaborators.replacement.isMarkedReplaced(headers.get(2L))).isTrue();
        assertThat(collaborators.replacement.isMarkedReplaced(headers.get(5L))).isFalse();

        headers.get(2L).setDirection("IMPORT");
        Map<String, List<Map<String, String>>> grid = Map.of("ALLOCATION", List.of(Map.of("BRANCH_UNIT_ID", "3")));
        when(workflow.getGridAttrs(2L)).thenReturn(grid);
        when(branchScope.branchGridIds(grid)).thenReturn(Set.of(3L));
        assertThat(collaborators.replacement.isSuperseded(headers.get(2L))).isFalse();
        assertThat(collaborators.replacement.isMarkedReplaced(headers.get(2L))).isTrue();

        headers.get(5L).setApprovalStatus("DuThao");
        assertThat(collaborators.replacement.isMarkedReplaced(headers.get(2L))).isFalse();
        headers.get(5L).setApprovalStatus("DaDuyet");
        exec.set("replacement.keep-approved-doc-types", "QDNH");
        assertThat(collaborators.replacement.isMarkedReplaced(headers.get(2L))).isFalse();
    }

    @Test
    void openingDocumentOfReplacedVersionShowsBranchOfNewVersion() {
        replaceBranchTwoWithFive();

        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getBranches()).extracting(b -> b.getDecisions().get(0).getDocNo())
                .containsExactly("QD-CC-2", "QD-CC-1-TT");
    }

    @Test
    void draftReplacementDoesNotMoveTheBranchYet() {
        replaceBranchTwoWithFive();
        headers.get(5L).setApprovalStatus("DuThao");

        DocDecisionTreeDto tree = service.build(headers.get(2L));

        assertThat(tree.getBranches()).extracting(b -> b.getDecisions().get(0).getDocNo())
                .contains("QD-CC-1");
        assertThat(collaborators.replacement.isSuperseded(headers.get(2L))).isFalse();
    }

    @Test
    void openingBranchLevelDecisionShowsParentChainAndSiblingBranches() {
        DocDecisionTreeDto tree = service.build(headers.get(2L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("QD-CUC");
        assertThat(tree.getBranches()).hasSize(2);
        assertThat(tree.getBranches().get(0).getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo)
                .containsExactly("QD-CC-1");
        assertThat(tree.getBranches().get(1).getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo)
                .containsExactly("QD-CC-2");
    }

    @Test
    void documentLinkedToBranchLevelDecisionAppearsInThatBranch() {
        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("QD-CUC");
        assertThat(tree.getBranches().get(0).getDocs()).extracting(DocDecisionTreeDto.Doc::getDocNo)
                .containsExactly("LXK-01");
        assertThat(tree.getBranches().get(1).getDocs()).isEmpty();
    }

    @Test
    void openingHigherLevelDecisionShowsItsBranchLevelDescendantsAsBranches() {
        DocDecisionTreeDto tree = service.build(headers.get(1L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("QD-CUC");
        assertThat(tree.getBranches()).extracting(b -> b.getDecisions().get(0).getDocNo())
                .containsExactly("QD-CC-1", "QD-CC-2");
    }

    @Test
    void exportBranchShowsDocumentSetOnlyAfterOpenedOrHavingDocuments() {
        DocDecisionTreeDto tree = service.build(headers.get(1L));
        // QĐ-CC-1 đã có Lệnh xuất kho ⇒ đã mở; QĐ-CC-2 chưa có gì ⇒ chờ "+" Hiển thị bộ hồ sơ đi kèm
        assertThat(tree.getBranches()).extracting(DocDecisionTreeDto.Branch::isStarted).containsExactly(true, false);

        attrs.put(3L, Map.of("ORG_LEVEL", "CHI_CUC", "EXEC_DOCS_OPENED", "true"));
        assertThat(service.build(headers.get(1L)).getBranches().get(1).isStarted()).isTrue();
    }

    @Test
    void branchLevelExportDecisionIsTheBranchOpeningDocumentOfItsBranch() {
        // X1 30/10: FE lấy QĐ đầu nhánh theo cờ branchOpening — QĐ Chi cục xuất (kể cả nhánh chưa mở) phải mang cờ, không
        // thì "+" mở bộ hồ sơ / Số QĐ của chứng từ / Kết thúc đều không tìm thấy đầu nhánh
        DocDecisionTreeDto tree = service.build(headers.get(1L));

        assertThat(tree.getBranches()).allSatisfy(b -> assertThat(b.getDecisions())
                .extracting(DocDecisionTreeDto.Node::isBranchOpening).containsExactly(true));
        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::isBranchOpening).containsExactly(false);
    }

    @Test
    void onlyBranchLevelExportDecisionIsBranchHead() {
        assertThat(service.isBranchHead(headers.get(2L))).isTrue();
        assertThat(service.isBranchHead(headers.get(1L))).isFalse();
        assertThat(service.isBranchHead(headers.get(4L))).isFalse();
    }

    @Test
    void importDecisionsWithSameLevelFieldKeepGridModel() {
        // QDNH (chiều nhập) cũng mang ISSUER_LEVEL "Cấp Chi Cục" — không được chuyển sang mô hình Quyết định Chi cục
        headers.values().forEach(h -> ReflectionTestUtils.setField(h, "direction", "IMPORT"));

        DocDecisionTreeDto tree = service.build(headers.get(2L));

        assertThat(tree.getBranches()).isEmpty();
        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("QD-CUC", "QD-CC-1");
    }

    @Test
    void withoutConfiguredFieldKeepsGridModel() {
        exec.set("branch-level-field", "");

        DocDecisionTreeDto tree = service.build(headers.get(2L));

        // Mô hình lưới: không có cột Chi cục trong lưới nào ⇒ không có nhánh, chuỗi là cả đường đi
        assertThat(tree.getBranches()).isEmpty();
        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("QD-CUC", "QD-CC-1");
    }
}
