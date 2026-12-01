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

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Luật cây tiến trình nhập theo md (0-thiet-ke-tong-quan.md §3.5.2, §4.3, §4.3.2): QĐ Cục (3, lưới Chi cục 10 và 20) →
 * QĐ giao nhiệm vụ Đã duyệt của Chi cục 10 (4, văn bản mở nhánh) → chứng từ của nhánh gắn QĐ 4.
 */
class DocDecisionTreeServiceImportRulesTest {
    private TestExecConfig exec;

    private static final String DECISION = "DECISION";
    private static final String REPLACED = "REPLACED_DOC";
    private static final long BRANCH_A = 10L;
    private static final long BRANCH_B = 20L;
    private static final long BRANCH_C = 30L;
    private static final Set<String> DECISION_TYPES = Set.of("QDNH");

    private final Map<Long, DocHeader> headers = new HashMap<>();
    private final Map<Long, Long> parentOf = new HashMap<>();
    private final Map<Long, Long> replacedBy = new HashMap<>();
    private final Map<Long, Map<String, String>> fields = new HashMap<>();
    private final Map<Long, Map<String, List<Map<String, String>>>> grids = new HashMap<>();

    private DocHeaderRepository headerRepo;
    private DocWorkflowSupport workflow;
    private DocBranchScope branchScope;
    private DocExecutionStatusService executionStatus;
    private DocDecisionTreeService service;
    private DocCrossRefRepository crossRefs;
    private WarehouseRepository warehouses;
    private DocExecutionCollaborators collab;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        headerRepo = mock(DocHeaderRepository.class);
        DocCrossRefRepository crossRefRepo = mock(DocCrossRefRepository.class);
        workflow = mock(DocWorkflowSupport.class);
        branchScope = mock(DocBranchScope.class);
        executionStatus = mock(DocExecutionStatusService.class);
        WarehouseRepository warehouseRepo = mock(WarehouseRepository.class);

        when(headerRepo.findActiveById(anyLong())).thenAnswer(i -> Optional.ofNullable(headers.get(i.<Long>getArgument(0)))
                .filter(h -> AppConstants.Status.isActive(h.getStatus())));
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

        when(executionStatus.appliesTo(anyString())).thenAnswer(i -> DECISION_TYPES.contains(i.<String>getArgument(0)));
        when(executionStatus.statusOf(any(DocHeader.class))).thenReturn("ChuaThucHien");
        when(workflow.getAttrs(any(DocHeader.class))).thenAnswer(i ->
                fields.getOrDefault(i.<DocHeader>getArgument(0).getDocHeaderId(), Map.of()));
        when(workflow.getGridAttrs(anyLong())).thenAnswer(i -> grids.getOrDefault(i.<Long>getArgument(0), Map.of()));
        when(workflow.getAttrsByDocHeaderIds(anyList())).thenAnswer(i -> {
            Map<Long, Map<String, String>> out = new HashMap<>();
            i.<List<Long>>getArgument(0).forEach(id -> out.put(id, fields.getOrDefault(id, Map.of())));
            return out;
        });
        when(workflow.getAttrsByDocHeaderIds(anyList(), anySet())).thenAnswer(i -> {
            Map<Long, Map<String, String>> out = new HashMap<>();
            Set<String> keys = i.getArgument(1);
            i.<List<Long>>getArgument(0).forEach(id -> {
                Map<String, String> own = new HashMap<>();
                fields.getOrDefault(id, Map.of()).forEach((k, v) -> {
                    if (keys.contains(k)) {
                        own.put(k, v);
                    }
                });
                out.put(id, own);
            });
            return out;
        });

        when(branchScope.gridValues(any(), anyString())).thenReturn(Set.of());
        when(branchScope.branchesOf(any(DocHeader.class))).thenReturn(Set.of());
        when(branchScope.syncWarehouses(any())).thenReturn(List.of());
        when(branchScope.warehouseName(anyLong())).thenAnswer(i -> "Chi cục " + i.getArgument(0));
        when(warehouseRepo.findAllById(any())).thenAnswer(i -> {
            List<Warehouse> out = new java.util.ArrayList<>();
            ((Iterable<Long>) i.getArgument(0)).forEach(id -> out.add(Warehouse.builder().id(id).name("Chi cục " + id)
                    .build()));
            return out;
        });

        add(3L, "QDNH", "CUC-01", null);
        add(4L, "QDNH", "GNV-A", 3L);
        grid(3L, BRANCH_A, BRANCH_B);
        grid(4L, BRANCH_A);

        var c = new DocExecutionCollaborators(crossRefRepo, headerRepo, workflow, branchScope);
        crossRefs = crossRefRepo;
        warehouses = warehouseRepo;
        collab = c;
        exec = c.exec;
        service = new DocDecisionTreeService(headerRepo, exec, crossRefRepo, warehouseRepo, workflow, executionStatus, branchScope,
                c.replacement, c.basisLinks, c.branchKinds, c.stocktakeRules, c.serialProgress);
        exec.set("self-branch-kinds", "QĐ kiểm kê định kỳ/đột xuất");
        exec.set("basis-only-kinds", "QĐ kiểm kê từ Cục");
    }

    private static DocCrossRef link(Long from, Long to, String type) {
        return DocCrossRef.builder().docHeaderId(from).linkDocHeaderId(to).linkType(type).build();
    }

    private void add(Long id, String docType, String docNo, Long parent) {
        headers.put(id, DocHeader.builder().docHeaderId(id).docTypeCode(docType).docNo(docNo).status(1)
                .direction("IMPORT").approvalStatus("DaDuyet").build());
        if (parent != null) {
            parentOf.put(id, parent);
        }
    }

    private void addDoc(Long id, String docType, Long parent, String approval) {
        add(id, docType, docType + "-" + id, parent);
        headers.get(id).setApprovalStatus(approval);
        when(branchScope.branchesOf(headers.get(id))).thenReturn(Set.of(BRANCH_A));
    }

    private void grid(long id, Long... branchIds) {
        List<Map<String, String>> rows = java.util.Arrays.stream(branchIds)
                .map(b -> Map.of(DocBranchScope.BRANCH_COL, String.valueOf(b))).toList();
        Map<String, List<Map<String, String>>> g = Map.of("ALLOCATION", rows);
        grids.put(id, g);
        when(branchScope.branchGridIds(g)).thenReturn(new LinkedHashSet<>(List.of(branchIds)));
    }

    private DocDecisionTreeDto.Branch branchA(DocDecisionTreeDto tree) {
        return tree.getBranches().stream().filter(b -> Long.valueOf(BRANCH_A).equals(b.getBranchUnitId()))
                .findFirst().orElseThrow();
    }

    // ---- Luật 1: nhánh chỉ bắt đầu khi ⊕ xác nhận ----

    @Test
    void approvedOpeningDecisionAndNewDocumentsDoNotStartTheBranch() {
        addDoc(6L, "PNK", 4L, "DuThao");

        DocDecisionTreeDto.Branch a = branchA(service.build(headers.get(4L)));

        assertThat(a.getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("GNV-A");
        assertThat(a.isStarted()).isFalse();
    }

    @Test
    void branchStartsOnlyWhenItsChiCucIsInTheStartedMarker() {
        when(executionStatus.branchAttrs(headers.get(3L))).thenReturn(Map.of("EXEC_STARTED_BRANCHES", "10"));

        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getBranches()).extracting(DocDecisionTreeDto.Branch::isStarted).containsExactly(true, false);
    }

    @Test
    void documentOfOldDataKeepsItsBranchStarted() {
        addDoc(6L, "PNK", 4L, "DaDuyet");
        when(executionStatus.legacyStarted(headers.get(6L))).thenReturn(true);

        assertThat(branchA(service.build(headers.get(4L))).isStarted()).isTrue();
    }

    @Test
    void selfRaisedDecisionAlsoNeedsTheStartConfirmation() {
        add(20L, "QDNH", "KK-CC", null);
        fields.put(20L, Map.of("DECISION_KIND", "QĐ kiểm kê định kỳ/đột xuất"));
        headers.get(20L).setApprovalStatus("DuThao");
        when(branchScope.gridValues(any(), eq(DocBranchScope.WAREHOUSE_COL))).thenReturn(Set.of(99L));
        when(branchScope.firstBranchAncestor(any())).thenReturn(BRANCH_A);
        when(executionStatus.selfStartBlockedReason(headers.get(20L), BRANCH_A)).thenReturn("chưa duyệt");

        DocDecisionTreeDto.Branch self = service.build(headers.get(20L)).getBranches().getFirst();
        assertThat(self.isStarted()).isFalse();
        assertThat(self.getStartBlockedReason()).isEqualTo("chưa duyệt");
        assertThat(service.isSelfBranchHead(headers.get(20L))).isTrue();
        assertThat(service.selfBranchUnit(headers.get(20L))).isEqualTo(BRANCH_A);
        assertThat(service.isSelfBranchHead(headers.get(4L))).isFalse();

        when(executionStatus.branchAttrs(headers.get(20L))).thenReturn(Map.of("EXEC_STARTED_BRANCHES", "10"));
        assertThat(service.build(headers.get(20L)).getBranches().getFirst().isStarted()).isTrue();
    }

    // ---- Đích ⊕ (startDocHeaderId): FE gọi start-execution bằng đúng id này, không suy theo chuỗi ----

    @Test
    void branchOfTheAllocationGridStartsOnItsCucDecisionAlsoUnderAPeerRoot() {
        add(13L, "QDNH", "CUC-02", null);
        replacedBy.put(3L, 13L);
        grid(13L, BRANCH_A, BRANCH_C);

        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getBranches()).extracting(DocDecisionTreeDto.Branch::getStartDocHeaderId).containsOnly(3L);
        assertThat(tree.getPeerRoots().getFirst().getBranches())
                .extracting(DocDecisionTreeDto.Branch::getStartDocHeaderId).containsOnly(13L);
    }

    @Test
    void selfRaisedDecisionWithoutBasisStartsOnItself() {
        add(20L, "QDNH", "KK-CC", null);
        fields.put(20L, Map.of("DECISION_KIND", "QĐ kiểm kê định kỳ/đột xuất"));
        when(branchScope.firstBranchAncestor(any())).thenReturn(BRANCH_A);

        DocDecisionTreeDto tree = service.build(headers.get(20L));

        assertThat(tree.getChain()).isEmpty();
        assertThat(tree.getBranches()).singleElement().satisfies(b -> {
            assertThat(b.getStartDocHeaderId()).isEqualTo(20L);
            assertThat(b.getBranchUnitId()).isEqualTo(BRANCH_A);
        });
    }

    @Test
    void selfRaisedDecisionBasedOnACucDecisionStillStartsOnItselfNotOnTheChainRoot() {
        // QĐ kiểm kê đột xuất của Chi cục căn cứ "QĐ kiểm kê từ Cục" (không lưới Chi cục): QĐ Cục nằm trong chuỗi, nhánh
        // vẫn mở bằng QĐ của Chi cục (0-thiet-ke-tong-quan.md §4.3.2) — trước đây FE lấy chuỗi cuối (QĐ Cục) ⇒ BE báo lỗi
        add(30L, "QDNH", "KK-CUC", null);
        fields.put(30L, Map.of("DECISION_KIND", "QĐ kiểm kê từ Cục"));
        add(31L, "QDNH", "KK-CC-DX", 30L);
        fields.put(31L, Map.of("DECISION_KIND", "QĐ kiểm kê định kỳ/đột xuất"));
        when(branchScope.firstBranchAncestor(any())).thenReturn(BRANCH_B);

        DocDecisionTreeDto tree = service.build(headers.get(31L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("KK-CUC");
        assertThat(tree.getBranches()).singleElement().satisfies(b -> {
            assertThat(b.getStartDocHeaderId()).isEqualTo(31L);
            assertThat(b.getBranchUnitId()).isEqualTo(BRANCH_B);
            assertThat(b.isStarted()).isFalse();
        });
        // start-execution với id này đi đường QĐ tự phát sinh (DocHeaderServiceImpl.startBranchExecution)
        assertThat(service.isSelfBranchHead(headers.get(31L))).isTrue();
        assertThat(service.isSelfBranchHead(headers.get(30L))).isFalse();
    }

    // ---- QĐ kiểm kê từ Cục chỉ là căn cứ, không mở nhánh (0-thiet-ke-tong-quan.md §3.2 dòng 119, §3.5.2, §4.3.2) ----

    /** QĐ kiểm kê từ Cục 30 (bảng Chi cục = A) + QĐ kiểm kê của Chi cục {@code id} căn cứ 30, kho → Chi cục {@code branch}. */
    private void stocktakeUnderCuc(Long id, String docNo, long warehouse, long branch) {
        if (!headers.containsKey(30L)) {
            add(30L, "QDNH", "KK-CUC", null);
            fields.put(30L, Map.of("DECISION_KIND", "QĐ kiểm kê từ Cục"));
            grid(30L, BRANCH_A);
        }
        add(id, "QDNH", docNo, 30L);
        fields.put(id, Map.of("DECISION_KIND", "QĐ kiểm kê định kỳ/đột xuất"));
        Map<String, List<Map<String, String>>> g = Map.of("PERIODIC_STOCKTAKE",
                List.of(Map.of(DocBranchScope.WAREHOUSE_COL, String.valueOf(warehouse))));
        grids.put(id, g);
        when(branchScope.gridValues(g, DocBranchScope.WAREHOUSE_COL)).thenReturn(Set.of(warehouse));
        when(branchScope.firstBranchAncestor(Set.of(warehouse))).thenReturn(branch);
    }

    @Test
    void stocktakeCucDecisionIsOnlyABasisAndDoesNotBranchFromItsChiCucGrid() {
        stocktakeUnderCuc(31L, "KK-CC-B", 92L, BRANCH_B);

        DocDecisionTreeDto tree = service.build(headers.get(31L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("KK-CUC");
        // Chi cục B không có trong bảng của QĐ Cục vẫn là nhánh; Chi cục A của bảng không sinh nhánh trống
        assertThat(tree.getBranches()).singleElement().satisfies(b -> {
            assertThat(b.getBranchUnitId()).isEqualTo(BRANCH_B);
            assertThat(b.getStartDocHeaderId()).isEqualTo(31L);
            assertThat(b.getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("KK-CC-B");
            assertThat(b.getDecisions().getFirst().isBranchOpening()).isTrue();
        });
        assertThat(service.isSelfBranchHead(headers.get(31L))).isTrue();
    }

    @Test
    void stocktakeDecisionsOfSeveralChiCucUnderOneCucBasisAreItsBranchesFromEitherEnd() {
        stocktakeUnderCuc(31L, "KK-CC-A", 91L, BRANCH_A);
        stocktakeUnderCuc(32L, "KK-CC-B", 92L, BRANCH_B);

        DocDecisionTreeDto fromCuc = service.build(headers.get(30L));
        assertThat(fromCuc.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("KK-CUC");
        assertThat(fromCuc.getBranches()).extracting(DocDecisionTreeDto.Branch::getBranchUnitId)
                .containsExactly(BRANCH_A, BRANCH_B);
        assertThat(fromCuc.getBranches()).extracting(DocDecisionTreeDto.Branch::getStartDocHeaderId)
                .containsExactly(31L, 32L);

        assertThat(service.build(headers.get(32L)).getBranches()).extracting(DocDecisionTreeDto.Branch::getBranchUnitId)
                .containsExactly(BRANCH_A, BRANCH_B);
    }

    @Test
    void startAndDocumentsRecordedOnTheCucDecisionBeforeTheChangeStillCount() {
        stocktakeUnderCuc(31L, "KK-CC-A", 91L, BRANCH_A);
        addDoc(40L, "BBKK", 30L, "DaDuyet");
        Map<String, String> legacy = Map.of("EXEC_STARTED_BRANCHES", "10");
        when(executionStatus.branchAttrs(headers.get(30L))).thenReturn(legacy);

        DocDecisionTreeDto.Branch a = service.build(headers.get(31L)).getBranches().getFirst();
        assertThat(a.isStarted()).isTrue();
        assertThat(a.getDocs()).extracting(DocDecisionTreeDto.Doc::getDocHeaderId).containsExactly(40L);
        assertThat(a.isEnded()).isFalse();

        when(executionStatus.finishedBranches(legacy)).thenReturn(Map.of("10", new DocExecutionStatusService.BranchFinish("2026-10-29T10:00:00", null)));
        assertThat(service.build(headers.get(31L)).getBranches().getFirst().isEnded()).isTrue();
    }

    // ---- Luật 4: thay QĐ Cục — 2 gốc ngang cấp ----

    @Test
    void replacedCucDecisionStaysAPeerRootAndSharedChiCucIsReadOnlyUnderTheNewOne() {
        add(13L, "QDNH", "CUC-02", null);
        replacedBy.put(3L, 13L);
        grid(13L, BRANCH_A, BRANCH_C);

        DocDecisionTreeDto fromOld = service.build(headers.get(4L));
        assertThat(fromOld.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("CUC-01");
        assertThat(branchA(fromOld).getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("GNV-A");
        assertThat(branchA(fromOld).isReadOnly()).isFalse();
        assertThat(fromOld.getPeerRoots()).extracting(p -> p.getNode().getDocNo()).containsExactly("CUC-02");
        var newBranches = fromOld.getPeerRoots().getFirst().getBranches();
        assertThat(newBranches).extracting(DocDecisionTreeDto.Branch::getBranchUnitId).containsExactly(BRANCH_A, BRANCH_C);
        assertThat(newBranches).extracting(DocDecisionTreeDto.Branch::isReadOnly).containsExactly(true, false);
        assertThat(newBranches.getFirst().getContinuedOnDocHeaderId()).isEqualTo(3L);
        assertThat(newBranches.getFirst().getDecisions()).isEmpty();

        DocDecisionTreeDto fromNew = service.build(headers.get(13L));
        assertThat(fromNew.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("CUC-02");
        assertThat(fromNew.getPeerRoots()).extracting(p -> p.getNode().getDocNo()).containsExactly("CUC-01");
    }

    @Test
    void draftReplacementIsNotShownAsPeerRoot() {
        add(13L, "QDNH", "CUC-02", null);
        headers.get(13L).setApprovalStatus("DuThao");
        replacedBy.put(3L, 13L);

        assertThat(service.build(headers.get(4L)).getPeerRoots()).isEmpty();
    }

    // ---- Luật 5: kiểm kê chỉ kết luận khi mọi BBKK Đã duyệt ----

    @Test
    void stocktakeConclusionWaitsForEveryMinutesOfTheBranch() {
        addDoc(6L, "BBKK", 4L, "DaDuyet");
        addDoc(7L, "BBKK", 4L, "ChoDuyet");
        grids.put(6L, Map.of("STOCKTAKE_RESULT", List.of(Map.of("ACTUAL_QTY", "10", "BOOK_QTY", "10"))));
        grids.put(7L, Map.of("STOCKTAKE_RESULT", List.of(Map.of("ACTUAL_QTY", "10", "BOOK_QTY", "10"))));

        assertThat(branchA(service.build(headers.get(4L))).getConditionContext()).isEmpty();

        headers.get(7L).setApprovalStatus("DaHuy");
        assertThat(branchA(service.build(headers.get(4L))).getConditionContext())
                .containsEntry("STOCKTAKE_HAS_DIFFERENCE", "false");
    }

    /**
     * L-2 (E2E P7 02/11): BBKK Từ chối (7036) được lập lại bằng Nhân bản (7059, Đã duyệt, có chênh lệch) — bản Từ chối không
     * còn hiệu lực nên không chặn kết luận (chi-cuc-bb-kk.md: chỉ BB Đã duyệt quyết định rẽ nhánh).
     */
    @Test
    void rejectedMinutesNoLongerHoldTheConclusion() {
        addDoc(6L, "BBKK", 4L, "TuChoi");
        addDoc(7L, "BBKK", 4L, "DaDuyet");
        grids.put(6L, Map.of("STOCKTAKE_RESULT", List.of(Map.of("ACTUAL_QTY", "150", "BOOK_QTY", "150"))));
        grids.put(7L, Map.of("STOCKTAKE_RESULT", List.of(Map.of("ACTUAL_QTY", "150", "BOOK_QTY", "200"))));

        assertThat(branchA(service.build(headers.get(4L))).getConditionContext())
                .containsEntry("STOCKTAKE_HAS_DIFFERENCE", "true");

        // Bản nhân bản còn Chờ duyệt ⇒ chưa kết luận (bản Từ chối không thay được nó)
        headers.get(7L).setApprovalStatus("ChoDuyet");
        assertThat(branchA(service.build(headers.get(4L))).getConditionContext())
                .doesNotContainKey("STOCKTAKE_HAS_DIFFERENCE");

        // Chỉ còn bản Từ chối ⇒ nhánh chưa có BB nào để kết luận
        headers.get(7L).setApprovalStatus("DaHuy");
        assertThat(branchA(service.build(headers.get(4L))).getConditionContext()).isEmpty();
    }

    // ---- Luật 6: NHVK trạng thái suy theo serial; luật 2: cờ khoá Hủy ----

    @Test
    void serialImportNodeStatusFollowsEnteredSerials() {
        addDoc(6L, "NHVK", 4L, "DuThao");
        headers.get(6L).setVoucherNo("PNK-01");
        fields.put(6L, Map.of("ACTUAL_QTY", "3"));
        grids.put(6L, Map.of("SERIAL", List.of(Map.of("SERIAL_NO", "S1"), Map.of("SERIAL_NO", "S2"))));
        when(headerRepo.findByDirectionAndDocNoOrderByDocHeaderIdDesc("IMPORT", "PNK-01")).thenReturn(List.of(
                DocHeader.builder().docHeaderId(50L).docNo("PNK-01").status(1).approvalStatus("DaDuyet").build()));

        DocDecisionTreeDto.Doc nhvk = branchA(service.build(headers.get(4L))).getDocs().getFirst();
        assertThat(nhvk.getProgressStatus()).isEqualTo("DangNhap");
        assertThat(nhvk.getProgressQty()).isEqualByComparingTo(BigDecimal.valueOf(2));
        assertThat(nhvk.getExpectedQty()).isEqualByComparingTo(BigDecimal.valueOf(3));
        assertThat(nhvk.getVoucherNo()).isEqualTo("PNK-01");

        grids.put(6L, Map.of("SERIAL", List.of(Map.of("SERIAL_NO", "L1", "LOT_QTY", "3"))));
        assertThat(branchA(service.build(headers.get(4L))).getDocs().getFirst().getProgressStatus())
                .isEqualTo("HoanThanh");

        when(headerRepo.findByDirectionAndDocNoOrderByDocHeaderIdDesc("IMPORT", "PNK-01")).thenReturn(List.of(
                DocHeader.builder().docHeaderId(50L).docNo("PNK-01").status(1).approvalStatus("DaHuy").build()));
        assertThat(branchA(service.build(headers.get(4L))).getDocs().getFirst().getProgressStatus())
                .isEqualTo("HuyTheoPhieu");

        // B5 (nhap-hang-vao-kho.md:124): PNK Từ chối cũng là Hủy theo phiếu; gửi duyệt lại ⇒ tính lại theo serial
        when(headerRepo.findByDirectionAndDocNoOrderByDocHeaderIdDesc("IMPORT", "PNK-01")).thenReturn(List.of(
                DocHeader.builder().docHeaderId(50L).docNo("PNK-01").status(1).approvalStatus("TuChoi").build()));
        assertThat(branchA(service.build(headers.get(4L))).getDocs().getFirst().getProgressStatus())
                .isEqualTo("HuyTheoPhieu");
        when(headerRepo.findByDirectionAndDocNoOrderByDocHeaderIdDesc("IMPORT", "PNK-01")).thenReturn(List.of(
                DocHeader.builder().docHeaderId(50L).docNo("PNK-01").status(1).approvalStatus("ChoDuyet").build()));
        assertThat(branchA(service.build(headers.get(4L))).getDocs().getFirst().getProgressStatus())
                .isEqualTo("HoanThanh");
    }

    // ---- Vòng 13 Q1: Công văn nhập hàng chỉ dựng cây ở KH · MTT (AP_DOMAIN IMPORT_BRANCH_ROOT_LIMITED_KIND) ----

    private void rootLimitedTo(String processKey, String kind) {
        List<String[]> rows = new java.util.ArrayList<>();
        rows.add(new String[]{"IMPORT_BRANCH_ROOT_LIMITED_KIND", processKey, kind});
        rows.add(new String[]{"IMPORT_BRANCH_OPENING_KIND", processKey, DocBranchKindsRootLimitAndKindGroupTest.GNV + "," + kind});
        service = new DocDecisionTreeService(headerRepo, exec, crossRefs, warehouses, workflow, executionStatus, branchScope,
                collab.replacement, collab.basisLinks, DocBranchKindsRootLimitAndKindGroupTest.kindsOf(rows),
                collab.stocktakeRules, collab.serialProgress);
    }

    @Test
    void officialLetterOfTheCucBuildsBranchesOnlyInTheProcessesListingIt() {
        String cv = DocBranchKindsRootLimitAndKindGroupTest.CV;
        fields.put(3L, Map.of("DECISION_KIND", cv));
        rootLimitedTo("NHAP_LTM_DTHAU", cv);

        headers.get(3L).setProcessKey("NHAP_LTM_DTHAU");
        DocDecisionTreeDto planned = service.build(headers.get(3L));
        assertThat(planned.getBranches()).extracting(DocDecisionTreeDto.Branch::getBranchUnitId)
                .containsExactly(BRANCH_A, BRANCH_B);
        assertThat(planned.getTreeKey()).startsWith("GRID:");

        // Hình thức khác: Công văn vẫn mở được (chuỗi chỉ đọc) nhưng không tách nhánh theo bảng Chi cục
        headers.get(3L).setProcessKey("NHAP_LTM_KHAC");
        DocDecisionTreeDto other = service.build(headers.get(3L));
        assertThat(other.getBranches()).isEmpty();
        assertThat(other.getTreeKey()).startsWith("CHAIN:");
        assertThat(other.getChain()).extracting(DocDecisionTreeDto.Node::getDocHeaderId).containsExactly(3L);
    }

    @Test
    void officialLetterOfTheChiCucOpensItsBranchLikeTheAssignmentDecision() {
        String cv = DocBranchKindsRootLimitAndKindGroupTest.CV;
        fields.put(3L, Map.of("DECISION_KIND", cv));
        fields.put(4L, Map.of("DECISION_KIND", cv, "ISSUING_ORG_NAME", "Chi cục 10"));
        headers.get(3L).setProcessKey("NHAP_LTM_DTHAU");
        headers.get(4L).setProcessKey("NHAP_LTM_DTHAU");
        grids.put(4L, Map.of());
        rootLimitedTo("NHAP_LTM_DTHAU", cv);

        DocDecisionTreeDto.Branch a = branchA(service.build(headers.get(4L)));

        assertThat(a.getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("GNV-A");
        assertThat(a.getDecisions().getFirst().isBranchOpening()).isTrue();
    }

    @Test
    void kindsNotLimitedKeepBuildingTheTreeInEveryProcess() {
        fields.put(3L, Map.of("DECISION_KIND", "Quyết định giao chỉ tiêu kế hoạch nhập hàng"));
        headers.get(3L).setProcessKey("NHAP_LTM_KHAC");
        rootLimitedTo("NHAP_LTM_DTHAU", DocBranchKindsRootLimitAndKindGroupTest.CV);

        assertThat(service.build(headers.get(3L)).getBranches()).extracting(DocDecisionTreeDto.Branch::getBranchUnitId)
                .containsExactly(BRANCH_A, BRANCH_B);
    }

    @Test
    void documentsOfAFinishedBranchAreCancelLockedExceptAfterFinishTypes() {
        addDoc(6L, "PNK", 4L, "DaDuyet");
        addDoc(7L, "BCKQ", 4L, "DaDuyet");
        when(executionStatus.isFinishExempt("BCKQ")).thenReturn(true);

        assertThat(branchA(service.build(headers.get(4L))).getDocs())
                .extracting(DocDecisionTreeDto.Doc::isCancelLocked).containsExactly(false, false);

        when(executionStatus.statusOf(headers.get(4L))).thenReturn("HoanThanh");
        DocDecisionTreeDto.Branch ended = branchA(service.build(headers.get(4L)));
        assertThat(ended.isEnded()).isTrue();
        assertThat(ended.getDocs()).extracting(DocDecisionTreeDto.Doc::isCancelLocked).containsExactly(true, false);
    }
}
