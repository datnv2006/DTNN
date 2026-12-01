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
 * Luật cây nhập vòng 8–10 (29/10/2026): mã nhánh lưu riêng (BRANCH_KEY) và văn bản thay thế nối nhánh cũ, BC kiểm kê theo
 * từng nhà kho, khoá ⊕ BB kiểm kê khi đã có BC, nhánh chờ của Chi cục chưa ra QĐ, VT ĐCNB mở nhánh bằng QĐ giao NV.
 * QĐ Cục 3 (lưới Chi cục 10, 20) → QĐ giao NV 4 của Chi cục 10.
 */
class DocDecisionTreeServiceBranchRulesTest {
    private TestExecConfig exec;

    private static final String DECISION = "DECISION";
    private static final String REPLACED = "REPLACED_DOC";
    private static final long BRANCH_A = 10L;
    private static final long BRANCH_B = 20L;
    private static final long BRANCH_C = 30L;
    private static final String GNV = "Quyết định giao nhiệm vụ nhập hàng cho các điểm kho";

    private final Map<Long, DocHeader> headers = new HashMap<>();
    private final Map<Long, Long> parentOf = new HashMap<>();
    private final Map<Long, Long> replacedBy = new HashMap<>();
    private final Map<Long, Map<String, String>> fields = new HashMap<>();
    private final Map<Long, Map<String, List<Map<String, String>>>> grids = new HashMap<>();

    private DocBranchScope branchScope;
    private DocExecutionStatusService executionStatus;
    private DocBranchKinds kinds;
    private DocDecisionTreeService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        DocHeaderRepository headerRepo = mock(DocHeaderRepository.class);
        DocCrossRefRepository crossRefRepo = mock(DocCrossRefRepository.class);
        DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
        branchScope = mock(DocBranchScope.class);
        executionStatus = mock(DocExecutionStatusService.class);
        kinds = mock(DocBranchKinds.class);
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

        when(executionStatus.appliesTo(anyString())).thenAnswer(i -> "QDNH".equals(i.getArgument(0)));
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
        when(branchScope.warehouseName(anyLong())).thenAnswer(i -> "Kho " + i.getArgument(0));
        when(warehouseRepo.findAllById(any())).thenAnswer(i -> {
            List<Warehouse> out = new java.util.ArrayList<>();
            ((Iterable<Long>) i.getArgument(0)).forEach(id -> out.add(Warehouse.builder().id(id).name("Kho " + id).build()));
            return out;
        });

        add(3L, "QDNH", "CUC-01", null);
        add(4L, "QDNH", "GNV-A", 3L);
        grid(3L, BRANCH_A, BRANCH_B);
        grid(4L, BRANCH_A);

        var c = new DocExecutionCollaborators(crossRefRepo, headerRepo, workflow, branchScope);
        exec = c.exec;
        service = new DocDecisionTreeService(headerRepo, exec, crossRefRepo, warehouseRepo, workflow, executionStatus, branchScope,
                c.replacement, c.basisLinks, kinds, c.stocktakeRules, c.serialProgress);
        exec.set("self-branch-kinds", "QĐ kiểm kê định kỳ/đột xuất,QĐ điều chuyển nội bộ Chi cục");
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

    private void addDoc(Long id, String docType, Long parent, String approval, String storehouse) {
        add(id, docType, docType + "-" + id, parent);
        headers.get(id).setApprovalStatus(approval);
        when(branchScope.branchesOf(headers.get(id))).thenReturn(Set.of(BRANCH_A));
        if (storehouse != null) {
            fields.put(id, Map.of(DocBranchScope.STOREHOUSE_COL, storehouse));
        }
    }

    private void grid(long id, Long... branchIds) {
        List<Map<String, String>> rows = java.util.Arrays.stream(branchIds)
                .map(b -> Map.of(DocBranchScope.BRANCH_COL, String.valueOf(b))).toList();
        Map<String, List<Map<String, String>>> g = Map.of("ALLOCATION", rows);
        grids.put(id, g);
        when(branchScope.branchGridIds(g)).thenReturn(new LinkedHashSet<>(List.of(branchIds)));
    }

    private void result(long id, String actual, String book) {
        grids.put(id, Map.of("STOCKTAKE_RESULT", List.of(Map.of("ACTUAL_QTY", actual, "BOOK_QTY", book))));
    }

    private static DocDecisionTreeDto.Branch branch(List<DocDecisionTreeDto.Branch> branches, long unit) {
        return branches.stream().filter(b -> Long.valueOf(unit).equals(b.getBranchUnitId())).findFirst().orElseThrow();
    }

    // ---- Mã nhánh ----

    @Test
    void branchesOfTheAllocationCarryTheirBranchKey() {
        DocDecisionTreeDto tree = service.build(headers.get(4L));

        assertThat(tree.getBranches()).extracting(DocDecisionTreeDto.Branch::getBranchKey).containsExactly("3:10", "3:20");
        assertThat(service.branchKeyOf(headers.get(4L))).contains("3:10");
        assertThat(service.branchKeyOf(headers.get(3L))).isEmpty();
    }

    @Test
    void replacingOpeningDocUnderTheNewCucDecisionJoinsTheOldBranch() {
        // QĐ Cục 13 thay QĐ Cục 3 (cả hai giữ Đã duyệt, gốc ngang cấp); GNV 14 căn cứ QĐ 13, thay GNV 4, chép mã 3:10
        add(13L, "QDNH", "CUC-02", null);
        replacedBy.put(3L, 13L);
        grid(13L, BRANCH_A, BRANCH_C);
        add(14L, "QDNH", "GNV-A2", 13L);
        replacedBy.put(4L, 14L);
        headers.get(14L).setBranchKey("3:10");

        DocDecisionTreeDto tree = service.build(headers.get(14L));

        // Dưới QĐ 13: nhánh Chi cục 10 chỉ đọc, không chứa GNV-A2
        DocDecisionTreeDto.Branch underNew = branch(tree.getBranches(), BRANCH_A);
        assertThat(underNew.isReadOnly()).isTrue();
        assertThat(underNew.getDecisions()).isEmpty();
        // Dưới QĐ 3 (gốc ngang cấp): GNV-A2 nối vào nhánh Chi cục 10 cùng GNV-A
        DocDecisionTreeDto.Branch old = branch(tree.getPeerRoots().getFirst().getBranches(), BRANCH_A);
        assertThat(old.getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("GNV-A", "GNV-A2");
        assertThat(service.branchKeyOf(headers.get(14L))).contains("3:10");
    }

    @Test
    void documentNodeCarriesItsStoredBranchKey() {
        addDoc(6L, "PNK", 4L, "DaDuyet", null);
        headers.get(6L).setBranchKey("3:10");

        DocDecisionTreeDto.Doc pnk = branch(service.build(headers.get(4L)).getBranches(), BRANCH_A).getDocs().getFirst();

        assertThat(pnk.getBranchKey()).isEqualTo("3:10");
        assertThat(service.branchKeyOf(headers.get(6L))).contains("3:10");
    }

    // ---- BC kiểm kê theo từng nhà kho ----

    @Test
    void stocktakeReportsAreDecidedPerStorehouse() {
        addDoc(6L, "BBKK", 4L, "DaDuyet", "101");
        addDoc(7L, "BBKK", 4L, "DaDuyet", "102");
        addDoc(8L, "BBKK", 4L, "ChoDuyet", "103");
        result(6L, "11", "10");
        result(7L, "10", "10");
        result(8L, "10", "10");

        DocDecisionTreeDto.Branch a = branch(service.build(headers.get(4L)).getBranches(), BRANCH_A);

        assertThat(a.getConditionContext())
                .containsEntry(DocDecisionTreeService.STOREHOUSE_DIFF, "true")
                .containsEntry(DocDecisionTreeService.STOREHOUSE_NO_DIFF, "true")
                .doesNotContainKey("STOCKTAKE_HAS_DIFFERENCE");
        assertThat(a.getStocktakeStorehouses()).extracting(DocDecisionTreeDto.StocktakeStorehouse::getStorehouseId)
                .containsExactly("101", "102", "103");
        assertThat(a.getStocktakeStorehouses().get(0).getConditionContext()).containsEntry("STOCKTAKE_HAS_DIFFERENCE", "true");
        assertThat(a.getStocktakeStorehouses().get(1).getConditionContext()).containsEntry("STOCKTAKE_HAS_DIFFERENCE", "false");
        assertThat(a.getStocktakeStorehouses().get(2).isMinutesApproved()).isFalse();
        assertThat(a.getStocktakeStorehouses().get(2).getConditionContext()).isEmpty();
        assertThat(a.getStocktakeStorehouses().get(0).getStorehouseName()).isEqualTo("Kho 101");
    }

    @Test
    void stocktakeDocsCarryTheirStorehouseSoReportsAttachToTheirRow() {
        addDoc(6L, "BBKK", 4L, "DaDuyet", "101");
        result(6L, "10", "10");
        addDoc(7L, "BCKK_KCL", 4L, "ChoDuyetTP", "101");
        addDoc(9L, "PNK", 4L, "DaDuyet", "101");

        List<DocDecisionTreeDto.Doc> docs = branch(service.build(headers.get(4L)).getBranches(), BRANCH_A).getDocs();

        assertThat(docs).filteredOn(d -> d.getDocHeaderId() == 6L).extracting(DocDecisionTreeDto.Doc::getStorehouseId)
                .containsExactly("101");
        assertThat(docs).filteredOn(d -> d.getDocHeaderId() == 7L).extracting(DocDecisionTreeDto.Doc::getStorehouseId)
                .containsExactly("101");
        // Chứng từ khác kiểm kê không mang nhà kho
        assertThat(docs).filteredOn(d -> d.getDocHeaderId() == 9L).extracting(DocDecisionTreeDto.Doc::getStorehouseId)
                .containsOnlyNulls();
    }

    @Test
    void branchWithDifferenceStillShowsNoDifferenceReportForCleanStorehouse() {
        addDoc(6L, "BBKK", 4L, "DaDuyet", "101");
        addDoc(7L, "BBKK", 4L, "DaDuyet", "102");
        result(6L, "11", "10");
        result(7L, "10", "10");

        Map<String, String> context = branch(service.build(headers.get(4L)).getBranches(), BRANCH_A).getConditionContext();

        assertThat(context).containsEntry("STOCKTAKE_HAS_DIFFERENCE", "true")
                .containsEntry(DocDecisionTreeService.STOREHOUSE_NO_DIFF, "true")
                .containsEntry(DocDecisionTreeService.STOREHOUSE_DIFF, "true");
    }

    @Test
    void storehouseWithAValidReportLocksAddingThatReportOnItsRowOnly() {
        addDoc(6L, "BBKK", 4L, "DaDuyet", "101");
        addDoc(8L, "BBKK", 4L, "DaDuyet", "102");
        result(6L, "10", "10");
        result(8L, "10", "10");
        addDoc(7L, "BCKK_KCL", 4L, "DuThao", "101");
        addDoc(10L, "BCKK_KCL", 4L, "DaHuy", "102");

        // Luật tắt: không khoá dòng nào (hành vi cũ)
        assertThat(branch(service.build(headers.get(4L)).getBranches(), BRANCH_A).getStocktakeStorehouses())
                .allMatch(s -> s.getLockedDocTypes().isEmpty());

        when(kinds.on(DocBranchKinds.Rule.STOCKTAKE_ONE_REPORT_PER_STOREHOUSE)).thenReturn(true);
        var rows = branch(service.build(headers.get(4L)).getBranches(), BRANCH_A).getStocktakeStorehouses();
        // Nhà kho 101 có BC Dự thảo (còn hiệu lực) ⇒ khoá; 102 chỉ có BC Đã hủy ⇒ vẫn lập được
        assertThat(rows).filteredOn(s -> "101".equals(s.getStorehouseId()))
                .flatExtracting(DocDecisionTreeDto.StocktakeStorehouse::getLockedDocTypes).containsExactly("BCKK_KCL");
        assertThat(rows).filteredOn(s -> "102".equals(s.getStorehouseId()))
                .flatExtracting(DocDecisionTreeDto.StocktakeStorehouse::getLockedDocTypes).isEmpty();

        headers.get(7L).setApprovalStatus("TuChoi");
        assertThat(branch(service.build(headers.get(4L)).getBranches(), BRANCH_A).getStocktakeStorehouses())
                .allMatch(s -> s.getLockedDocTypes().isEmpty());
    }

    @Test
    void minutesAreLockedOnceTheBranchHasAPendingOrApprovedReport() {
        addDoc(6L, "BBKK", 4L, "DaDuyet", "101");
        result(6L, "10", "10");
        addDoc(7L, "BCKK_KCL", 4L, "ChoDuyetTP", "101");

        assertThat(branch(service.build(headers.get(4L)).getBranches(), BRANCH_A).getLockedDocTypes()).isEmpty();

        when(kinds.on(DocBranchKinds.Rule.STOCKTAKE_LOCK_AFTER_REPORT)).thenReturn(true);
        assertThat(branch(service.build(headers.get(4L)).getBranches(), BRANCH_A).getLockedDocTypes())
                .containsExactly("BBKK");

        headers.get(7L).setApprovalStatus("TuChoi");
        assertThat(branch(service.build(headers.get(4L)).getBranches(), BRANCH_A).getLockedDocTypes()).isEmpty();
    }

    // ---- QĐ kiểm kê từ Cục: mỗi Chi cục trong bảng là một nhánh ----

    @Test
    void chiCucWithoutItsOwnDecisionShowsAWaitingBranchWhenEnabled() {
        fields.put(3L, Map.of("DECISION_KIND", "QĐ kiểm kê từ Cục"));
        parentOf.remove(4L);
        add(20L, "QDNH", "KK-CC-A", 3L);
        fields.put(20L, Map.of("DECISION_KIND", "QĐ kiểm kê định kỳ/đột xuất"));
        when(branchScope.gridValues(any(), eq(DocBranchScope.WAREHOUSE_COL))).thenReturn(Set.of(99L));
        when(branchScope.firstBranchAncestor(any())).thenReturn(BRANCH_A);
        when(executionStatus.ownDecisionMissingReason(BRANCH_B)).thenReturn("chưa có QĐ");

        assertThat(service.build(headers.get(3L)).getBranches()).extracting(DocDecisionTreeDto.Branch::getBranchUnitId)
                .containsExactly(BRANCH_A);

        when(kinds.on(DocBranchKinds.Rule.BASIS_BRANCH_PLACEHOLDER)).thenReturn(true);
        List<DocDecisionTreeDto.Branch> branches = service.build(headers.get(3L)).getBranches();

        assertThat(branches).extracting(DocDecisionTreeDto.Branch::getBranchUnitId).containsExactly(BRANCH_A, BRANCH_B);
        assertThat(branches.get(0).getBranchKey()).isEqualTo("20:10");
        DocDecisionTreeDto.Branch waiting = branches.get(1);
        assertThat(waiting.isStarted()).isFalse();
        assertThat(waiting.getStartBlockedReason()).isEqualTo("chưa có QĐ");
        assertThat(waiting.getStartDocHeaderId()).isNull();
        assertThat(waiting.getBranchKey()).isNull();
    }

    // ---- VT ĐCNB trong 1 Chi cục: QĐ ĐCNB Chi cục là gốc, QĐ giao NV mở nhánh ----

    @Test
    void selfRootedTransferOpensTheBranchWithTheConfiguredOpeningKind() {
        add(20L, "QDNH", "DCNB-CC", null);
        headers.get(20L).setProcessKey("NHAP_VT_DCNB");
        fields.put(20L, Map.of("DECISION_KIND", "QĐ điều chuyển nội bộ Chi cục"));
        add(21L, "QDNH", "GNV-DCNB", 20L);
        fields.put(21L, Map.of("DECISION_KIND", GNV));
        when(branchScope.gridValues(any(), eq(DocBranchScope.WAREHOUSE_COL))).thenReturn(Set.of(99L));
        when(branchScope.firstBranchAncestor(any())).thenReturn(BRANCH_A);
        when(kinds.opening("NHAP_VT_DCNB")).thenReturn(Set.of(GNV));
        when(executionStatus.selfStartBlockedReason(headers.get(20L), BRANCH_A)).thenReturn(null);

        DocDecisionTreeDto.Branch self = service.build(headers.get(20L)).getBranches().getFirst();

        assertThat(self.getDecisions()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("DCNB-CC", "GNV-DCNB");
        assertThat(self.getDecisions()).extracting(DocDecisionTreeDto.Node::isBranchOpening).containsExactly(false, true);
        assertThat(self.getBranchKey()).isEqualTo("20:10");
    }

    @Test
    void selfRootedDecisionOfAnOpeningKindStaysTheOpeningDocument() {
        add(20L, "QDNH", "DCNB-CC", null);
        headers.get(20L).setProcessKey("NHAP_LTM_DCNB");
        fields.put(20L, Map.of("DECISION_KIND", "QĐ điều chuyển nội bộ Chi cục"));
        when(branchScope.gridValues(any(), eq(DocBranchScope.WAREHOUSE_COL))).thenReturn(Set.of(99L));
        when(branchScope.firstBranchAncestor(any())).thenReturn(BRANCH_A);
        when(kinds.opening("NHAP_LTM_DCNB")).thenReturn(Set.of("QĐ điều chuyển nội bộ Chi cục"));

        DocDecisionTreeDto.Branch self = service.build(headers.get(20L)).getBranches().getFirst();

        assertThat(self.getDecisions()).extracting(DocDecisionTreeDto.Node::isBranchOpening).containsExactly(true);
    }
}
