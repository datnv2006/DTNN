package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocDecisionTreeDto;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.Warehouse;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.when;

/**
 * Mô hình lưới (chiều nhập, chưa bật {@code doc-execution.branch-level-*}): QĐ TTg (1) → QĐ Bộ (2) → QĐ Cục (3, lưới có
 * hai Chi cục 10 và 20) → QĐ giao nhiệm vụ của từng Chi cục (4 → Chi cục 10, 5 → Chi cục 20); Phiếu nhập kho (6) gắn
 * vào QĐ 4 bằng liên kết DECISION.
 */
class DocDecisionTreeServiceGridModelTest {
    private TestExecConfig exec;

    private static final String DECISION = "DECISION";
    private static final long BRANCH_A = 10L;
    private static final long BRANCH_B = 20L;
    private static final Set<String> DECISION_TYPES = Set.of("QDNH_TTG", "QDNH_BTC", "QDNH", "QDGNVDK");

    private final Map<Long, DocHeader> headers = new HashMap<>();
    /** con → cha (liên kết DECISION). */
    private final Map<Long, Long> parentOf = new HashMap<>();
    private final Map<Long, String> statusOf = new HashMap<>();
    private final Map<Long, Map<String, List<Map<String, String>>>> grids = new HashMap<>();

    private DocHeaderRepository headerRepo;
    private DocCrossRefRepository crossRefRepo;
    private DocWorkflowSupport workflow;
    private DocBranchScope branchScope;
    private DocExecutionStatusService executionStatus;
    private DocDecisionTreeService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        headerRepo = mock(DocHeaderRepository.class);
        crossRefRepo = mock(DocCrossRefRepository.class);
        workflow = mock(DocWorkflowSupport.class);
        branchScope = mock(DocBranchScope.class);
        executionStatus = mock(DocExecutionStatusService.class);
        WarehouseRepository warehouseRepo = mock(WarehouseRepository.class);

        add(1L, "QDNH_TTG", "TTG-01", null);
        add(2L, "QDNH_BTC", "BTC-01", 1L);
        add(3L, "QDNH", "CUC-01", 2L);
        add(4L, "QDGNVDK", "GNV-A", 3L);
        add(5L, "QDGNVDK", "GNV-B", 3L);
        add(6L, "PNK", "PNK-06", 4L);

        when(headerRepo.findActiveById(anyLong())).thenAnswer(i -> Optional.ofNullable(headers.get(i.<Long>getArgument(0)))
                .filter(h -> AppConstants.Status.isActive(h.getStatus())));
        // DocBasisLinks.parentIds chỉ tin liên kết khi cha còn hiệu lực
        when(headerRepo.existsActiveById(anyLong())).thenAnswer(i -> Optional.ofNullable(headers.get(i.<Long>getArgument(0)))
                .filter(h -> AppConstants.Status.isActive(h.getStatus())).isPresent());
        when(headerRepo.findAllById(anyCollection())).thenAnswer(i -> ((Collection<Long>) i.getArgument(0)).stream()
                .map(headers::get).filter(Objects::nonNull).toList());
        when(crossRefRepo.findByDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> {
            Long parent = parentOf.get(i.<Long>getArgument(0));
            return parent == null ? List.of() : List.of(DocCrossRef.builder().docHeaderId(i.<Long>getArgument(0))
                    .linkDocHeaderId(parent).linkType(DECISION).build());
        });
        when(crossRefRepo.findByLinkDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> parentOf.entrySet().stream()
                .filter(e -> e.getValue().equals(i.<Long>getArgument(0)))
                .map(e -> DocCrossRef.builder().docHeaderId(e.getKey()).linkDocHeaderId(e.getValue()).linkType(DECISION).build())
                .toList());

        when(executionStatus.appliesTo(anyString())).thenAnswer(i -> DECISION_TYPES.contains(i.<String>getArgument(0)));
        when(executionStatus.statusOf(any(DocHeader.class))).thenAnswer(i ->
                statusOf.getOrDefault(i.<DocHeader>getArgument(0).getDocHeaderId(), "ChuaThucHien"));
        when(workflow.getAttrs(any(DocHeader.class))).thenReturn(Map.of());
        when(workflow.getGridAttrs(anyLong())).thenAnswer(i -> grids.getOrDefault(i.<Long>getArgument(0), Map.of()));

        when(branchScope.gridValues(any(), anyString())).thenReturn(Set.of());
        when(branchScope.branchesOf(any(DocHeader.class))).thenReturn(Set.of());
        when(branchScope.firstBranchAncestor(any())).thenReturn(null);
        when(branchScope.syncWarehouses(any())).thenReturn(List.of());
        when(branchScope.warehouseName(BRANCH_A)).thenReturn("Chi cục A");
        when(branchScope.warehouseName(BRANCH_B)).thenReturn("Chi cục B");
        when(warehouseRepo.findAllById(any())).thenReturn(List.of(
                Warehouse.builder().id(BRANCH_A).name("Chi cục A").build(),
                Warehouse.builder().id(BRANCH_B).name("Chi cục B").build()));

        useGrid(3L, BRANCH_A, BRANCH_B);
        useGrid(4L, BRANCH_A);
        useGrid(5L, BRANCH_B);

        var c = new DocExecutionCollaborators(crossRefRepo, headerRepo, workflow, branchScope);
        exec = c.exec;
        service = new DocDecisionTreeService(headerRepo, exec, crossRefRepo, warehouseRepo, workflow, executionStatus, branchScope,
                c.replacement, c.basisLinks, c.branchKinds, c.stocktakeRules,
                c.serialProgress);
    }

    private void add(Long id, String docType, String docNo, Long parent) {
        headers.put(id, DocHeader.builder().docHeaderId(id).docTypeCode(docType).docNo(docNo).status(1)
                .direction("IMPORT").build());
        if (parent != null) {
            parentOf.put(id, parent);
        }
    }

    @Test
    void treeCarriesRootAndACacheKeySharedByDocumentsOfTheSameTree() {
        var fromDoc = service.build(headers.get(6L));
        var fromBranchDecision = service.build(headers.get(5L));
        var fromAnchor = service.build(headers.get(3L));
        var fromTop = service.build(headers.get(1L));
        assertThat(fromDoc.getRootDocHeaderId()).isEqualTo(1L);
        // Chứng từ của nhánh, QĐ của nhánh khác, chính QĐ sinh nhánh: cùng chuỗi tới QĐ sinh nhánh ⇒ cùng cây, cùng khoá
        assertThat(fromDoc.getTreeKey()).isEqualTo("GRID:1,2,3")
                .isEqualTo(fromBranchDecision.getTreeKey()).isEqualTo(fromAnchor.getTreeKey());
        // Mở từ QĐ cấp trên (chưa tới QĐ sinh nhánh): cây khác ⇒ khoá khác dù cùng gốc
        assertThat(fromTop.getRootDocHeaderId()).isEqualTo(1L);
        assertThat(fromTop.getTreeKey()).isNotEqualTo(fromDoc.getTreeKey());
    }

    @Test
    void offsettingStocktakeDifferencesStillChooseTheDiscrepancyBranch() {
        headers.get(6L).setDocTypeCode("BBKK");
        headers.get(6L).setApprovalStatus("DaDuyet");
        when(branchScope.branchesOf(headers.get(6L))).thenReturn(Set.of(BRANCH_A));
        grids.put(6L, Map.of("STOCKTAKE_RESULT", List.of(
                Map.of("ACTUAL_QTY", "15", "BOOK_QTY", "10"),
                Map.of("ACTUAL_QTY", "5", "BOOK_QTY", "10"))));
        var branches = service.build(headers.get(4L)).getBranches();
        assertThat(branches.get(0).getConditionContext()).containsEntry("STOCKTAKE_HAS_DIFFERENCE", "true")
                .containsEntry("STOCKTAKE_RESOLUTION_APPROVED", "false");
        assertThat(branches.get(1).getConditionContext()).isEmpty();
    }

    @Test
    void onlyApprovedCompleteStocktakesCanAssertThereIsNoDifference() {
        headers.get(6L).setDocTypeCode("BBKK");
        headers.get(6L).setApprovalStatus("DuThao");
        grids.put(6L, Map.of("STOCKTAKE_RESULT", List.of(Map.of("ACTUAL_QTY", "10", "BOOK_QTY", "10"))));
        assertThat(service.build(headers.get(4L)).getBranches().get(0).getConditionContext()).isEmpty();
        headers.get(6L).setApprovalStatus("DaDuyet");
        assertThat(service.build(headers.get(4L)).getBranches().get(0).getConditionContext())
                .containsEntry("STOCKTAKE_HAS_DIFFERENCE", "false");
        grids.put(6L, Map.of("STOCKTAKE_RESULT", List.of(Map.of("ACTUAL_QTY", "10"))));
        assertThat(service.build(headers.get(4L)).getBranches().get(0).getConditionContext()).isEmpty();
    }

    @Test
    void resolutionMustBeApprovedAndLinkedToThisStocktakeDecisionAndBranch() {
        headers.get(6L).setDocTypeCode("BBKK");
        headers.get(6L).setApprovalStatus("DaDuyet");
        grids.put(6L, Map.of("STOCKTAKE_RESULT", List.of(Map.of("ACTUAL_QTY", "11", "BOOK_QTY", "10"))));
        when(workflow.getAttrs(headers.get(3L))).thenReturn(Map.of("DECISION_KIND", "QĐ kiểm kê từ Cục"));
        add(7L, "QDNH", "RESOLUTION", 3L);
        headers.get(7L).setApprovalStatus("DaDuyet");
        when(workflow.getAttrs(headers.get(7L))).thenReturn(Map.of("DECISION_KIND", "Quyết định xử lý chênh lệch kiểm kê"));
        when(branchScope.branchesOf(headers.get(7L))).thenReturn(Set.of(BRANCH_A));
        assertThat(service.build(headers.get(4L)).getBranches().get(0).getConditionContext())
                .containsEntry("STOCKTAKE_RESOLUTION_APPROVED", "true");
        headers.get(7L).setApprovalStatus("DuThao");
        assertThat(service.build(headers.get(4L)).getBranches().get(0).getConditionContext())
                .containsEntry("STOCKTAKE_RESOLUTION_APPROVED", "false");
        headers.get(7L).setApprovalStatus("DaDuyet");
        parentOf.put(7L, 2L); // same kind/unit, a different decision chain
        assertThat(service.build(headers.get(4L)).getBranches().get(0).getConditionContext())
                .containsEntry("STOCKTAKE_RESOLUTION_APPROVED", "false");
    }

    /** Lưới của chứng từ {@code id} có cột Chi cục = {@code branchIds}; mỗi lưới một map riêng để stub khớp theo nội dung. */
    private void useGrid(long id, Long... branchIds) {
        List<Map<String, String>> rows = java.util.Arrays.stream(branchIds)
                .map(b -> Map.of(DocBranchScope.BRANCH_COL, String.valueOf(b))).toList();
        Map<String, List<Map<String, String>>> grid = Map.of("ALLOCATION", rows);
        grids.put(id, grid);
        when(branchScope.branchGridIds(grid))
                .thenReturn(new LinkedHashSet<>(List.of(branchIds)));
    }

    @Test
    void openingBranchDecisionBuildsChainUpToAnchorAndOneBranchPerGridRow() {
        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo)
                .containsExactly("TTG-01", "BTC-01", "CUC-01");
        assertThat(tree.getBranches()).extracting(DocDecisionTreeDto.Branch::getBranchUnitId)
                .containsExactly(BRANCH_A, BRANCH_B);
        assertThat(tree.getBranches()).extracting(DocDecisionTreeDto.Branch::getBranchName)
                .containsExactly("Chi cục A", "Chi cục B");
        assertThat(tree.getBranches().get(0).getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo)
                .containsExactly("GNV-A");
        assertThat(tree.getBranches().get(1).getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo)
                .containsExactly("GNV-B");
    }

    @Test
    void openingAnchorDecisionGivesTheSameTree() {
        DocDecisionTreeDto tree = service.build(headers.get(3L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo)
                .containsExactly("TTG-01", "BTC-01", "CUC-01");
        assertThat(tree.getBranches()).extracting(DocDecisionTreeDto.Branch::getBranchUnitId)
                .containsExactly(BRANCH_A, BRANCH_B);
    }

    /** Mô tả hành vi HIỆN TẠI: mô hình lưới chỉ đi ngược lên, nên mở QĐ cấp trên Quyết định sinh nhánh thì chưa có nhánh. */
    @Test
    void openingDecisionAboveTheAnchorStopsAtItselfWithoutBranches() {
        DocDecisionTreeDto tree = service.build(headers.get(2L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("TTG-01", "BTC-01");
        assertThat(tree.getBranches()).isEmpty();
    }

    @Test
    void documentOpenedFromBranchResolvesToSameTreeAndAppearsInItsBranch() {
        DocDecisionTreeDto tree = service.build(headers.get(6L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo)
                .containsExactly("TTG-01", "BTC-01", "CUC-01");
        assertThat(tree.getBranches().get(0).getDocs()).extracting(DocDecisionTreeDto.Doc::getDocNo)
                .containsExactly("PNK-06");
        assertThat(tree.getBranches().get(1).getDocs()).isEmpty();
    }

    @Test
    void branchDocsCarryContractNoReadInOneBatch() {
        when(workflow.getAttrsByDocHeaderIds(eq(List.of(6L)), anySet())).thenReturn(Map.of(6L, Map.of("CONTRACT_NO", " HD-06 ")));

        DocDecisionTreeDto tree = service.build(headers.get(6L));

        assertThat(tree.getBranches().get(0).getDocs()).extracting(DocDecisionTreeDto.Doc::getContractNo)
                .containsExactly("HD-06");
    }

    @Test
    void branchDocWithoutContractNoKeepsItNull() {
        DocDecisionTreeDto tree = service.build(headers.get(6L));

        assertThat(tree.getBranches().get(0).getDocs()).extracting(DocDecisionTreeDto.Doc::getContractNo)
                .containsExactly((String) null);
    }

    @Test
    void documentWithWarehouseOfAnotherBranchIsDroppedAndUnknownBranchIsKept() {
        add(7L, "PNK", "PNK-07", 4L);
        add(8L, "PNK", "PNK-08", 4L);
        when(branchScope.branchesOf(headers.get(6L))).thenReturn(Set.of(BRANCH_A));
        when(branchScope.branchesOf(headers.get(7L))).thenReturn(Set.of(BRANCH_B));
        // 8: không suy được Chi cục (mặc định rỗng) ⇒ giữ — chỉ bỏ khi chắc chắn lệch

        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getBranches().get(0).getDocs()).extracting(DocDecisionTreeDto.Doc::getDocNo)
                .containsExactly("PNK-06", "PNK-08");
    }

    @Test
    void branchIsEndedOnlyWhenItsHeadDecisionIsCompleted() {
        statusOf.put(4L, "HoanThanh");

        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getBranches().get(0).isEnded()).isTrue();
        assertThat(tree.getBranches().get(1).isEnded()).isFalse();
    }

    @Test
    void branchWithoutChildDecisionIsStillListedAndNotEnded() {
        headers.remove(5L);
        parentOf.remove(5L);

        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getBranches()).hasSize(2);
        DocDecisionTreeDto.Branch empty = tree.getBranches().get(1);
        assertThat(empty.getBranchUnitId()).isEqualTo(BRANCH_B);
        assertThat(empty.getDecisions()).isEmpty();
        assertThat(empty.getDocs()).isEmpty();
        assertThat(empty.isEnded()).isFalse();
    }

    @Test
    void childDecisionWithoutDerivableBranchGetsItsOwnBranchNamedByDocNo() {
        add(9L, "QDGNVDK", "GNV-9", 3L);

        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getBranches()).hasSize(3);
        DocDecisionTreeDto.Branch orphan = tree.getBranches().get(2);
        assertThat(orphan.getBranchUnitId()).isNull();
        assertThat(orphan.getBranchName()).isEqualTo("GNV-9");
        assertThat(orphan.getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("GNV-9");
    }

    @Test
    void inactiveChildDecisionIsLeftOut() {
        ReflectionTestUtils.setField(headers.get(5L), "status", 0);

        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getBranches().get(1).getDecisions()).isEmpty();
    }

    @Test
    void inactiveParentCutsTheChain() {
        ReflectionTestUtils.setField(headers.get(2L), "status", 0);

        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("CUC-01");
    }

    @Test
    void parentWithSmallestSeqNoWinsRegardlessOfRepositoryOrder() {
        // Chứng từ 6 liên kết DECISION tới hai cấp trên: QĐ Cục (3) SEQ 2 và QĐ Bộ (2) SEQ 1
        DocCrossRef toCuc = DocCrossRef.builder().crossRefId(20L).docHeaderId(6L).linkDocHeaderId(3L)
                .linkType(DECISION).seqNo(2).build();
        DocCrossRef toBo = DocCrossRef.builder().crossRefId(10L).docHeaderId(6L).linkDocHeaderId(2L)
                .linkType(DECISION).seqNo(1).build();

        when(crossRefRepo.findByDocHeaderIdAndLinkType(6L, DECISION)).thenReturn(List.of(toCuc, toBo));
        List<String> cucFirst = service.build(headers.get(6L)).getChain().stream()
                .map(DocDecisionTreeDto.Node::getDocNo).toList();
        when(crossRefRepo.findByDocHeaderIdAndLinkType(6L, DECISION)).thenReturn(List.of(toBo, toCuc));
        List<String> boFirst = service.build(headers.get(6L)).getChain().stream()
                .map(DocDecisionTreeDto.Node::getDocNo).toList();

        assertThat(cucFirst).containsExactly("TTG-01", "BTC-01");
        assertThat(boFirst).containsExactly("TTG-01", "BTC-01");
    }

    @Test
    void documentsCarryTheFinishExemptFlagFromExecutionStatusService() {
        when(executionStatus.isFinishExempt("PNK")).thenReturn(true);

        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getBranches().get(0).getDocs()).extracting(DocDecisionTreeDto.Doc::isFinishExempt)
                .containsExactly(true);
    }

    @Test
    void circularDecisionLinksDoNotLoopForever() {
        parentOf.put(1L, 3L);

        assertThatCode(() -> service.build(headers.get(3L))).doesNotThrowAnyException();
        assertThat(service.build(headers.get(3L)).getChain()).extracting(DocDecisionTreeDto.Node::getDocNo)
                .containsExactly("TTG-01", "BTC-01", "CUC-01");
    }
}
