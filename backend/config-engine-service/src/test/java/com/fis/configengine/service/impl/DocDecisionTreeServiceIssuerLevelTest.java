package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocDecisionTreeDto;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Mô hình "Quyết định cấp Chi cục là một nhánh" với cấu hình THẬT của {@code application.yml}:
 * {@code doc-execution.branch-level-field=ISSUER_LEVEL}, {@code branch-level-values=4,Cấp Chi Cục}
 * (DB 14/10/2026: ISSUER_LEVEL của QDXH lưu mã {@code 4} hoặc tên {@code Cấp Chi Cục} tuỳ nguồn chọn).
 *
 * <p>QĐ Cục (1, cấp "3") có các QĐ con: 2 ("4"), 3 ("Cấp Chi Cục"), 4 ("cấp chi cục"), 5 (" 4 ") — đều là Chi cục — và
 * 6 ("14") không phải Chi cục. Các Lệnh xuất kho gắn vào QĐ Chi cục 2 ở test lọc chứng từ.</p>
 */
class DocDecisionTreeServiceIssuerLevelTest {
    private TestExecConfig exec;

    private static final String DECISION = "DECISION";
    private static final long BRANCH_A = 10L;
    private static final long BRANCH_B = 20L;

    private final Map<Long, DocHeader> headers = new HashMap<>();
    private final Map<Long, Map<String, String>> attrs = new HashMap<>();
    /** con → cha (liên kết DECISION). */
    private final Map<Long, Long> parentOf = new HashMap<>();

    private DocWorkflowSupport workflow;
    private DocBranchScope branchScope;
    private DocDecisionTreeService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        DocHeaderRepository headerRepo = mock(DocHeaderRepository.class);
        DocCrossRefRepository crossRefRepo = mock(DocCrossRefRepository.class);
        workflow = mock(DocWorkflowSupport.class);
        DocExecutionStatusService executionStatus = mock(DocExecutionStatusService.class);
        branchScope = mock(DocBranchScope.class);

        add(1L, "QDXH", "QD-CUC", "3", null);
        add(2L, "QDXH", "QD-CC-4", "4", 1L);
        add(3L, "QDXH", "QD-CC-TEN", "Cấp Chi Cục", 1L);
        add(4L, "QDXH", "QD-CC-LOWER", "cấp chi cục", 1L);
        add(5L, "QDXH", "QD-CC-SPACE", " 4 ", 1L);
        add(6L, "QDXH", "QD-KHAC", "14", 1L);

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

        when(executionStatus.appliesTo(anyString())).thenAnswer(i -> "QDXH".equals(i.<String>getArgument(0)));
        when(executionStatus.statusOf(any(DocHeader.class))).thenReturn("ChuaThucHien");
        when(workflow.getAttrs(any(DocHeader.class))).thenAnswer(i -> attrs.getOrDefault(
                i.<DocHeader>getArgument(0).getDocHeaderId(), Map.of()));
        when(workflow.getGridAttrs(anyLong())).thenAnswer(i -> Map.of("GRID-OF", List.of(
                Map.of("ID", String.valueOf(i.<Long>getArgument(0))))));

        when(branchScope.gridValues(any(), anyString())).thenReturn(Set.of());
        when(branchScope.branchesOf(any(DocHeader.class))).thenReturn(Set.of());
        when(branchScope.firstBranchAncestor(any())).thenReturn(null);
        when(branchScope.syncWarehouses(any())).thenReturn(List.of());
        when(branchScope.warehouseName(BRANCH_A)).thenReturn("Chi cục A");

        var c = new DocExecutionCollaborators(crossRefRepo, headerRepo, workflow, branchScope);
        exec = c.exec;
        service = new DocDecisionTreeService(headerRepo, exec, crossRefRepo, mock(WarehouseRepository.class), workflow,
                executionStatus, branchScope, c.replacement, c.basisLinks, c.branchKinds, c.stocktakeRules,
                c.serialProgress);
        // Đúng giá trị application.yml
        exec.set("branch-level-field", "ISSUER_LEVEL");
        exec.set("branch-level-values", "4,Cấp Chi Cục");
    }

    private void add(Long id, String docType, String docNo, String level, Long parent) {
        headers.put(id, DocHeader.builder().docHeaderId(id).docTypeCode(docType).docNo(docNo).status(1)
                .direction("EXPORT").build());
        attrs.put(id, level == null ? Map.of() : Map.of("ISSUER_LEVEL", level));
        if (parent != null) {
            parentOf.put(id, parent);
        }
    }

    /** Chi cục của QĐ {@code id} suy từ cột Chi cục trong lưới của nó. */
    private void branchOfDecision(long id, long branchId) {
        Map<String, List<Map<String, String>>> grid = Map.of("GRID-OF", List.of(Map.of("ID", String.valueOf(id))));
        when(branchScope.branchGridIds(grid))
                .thenReturn(new LinkedHashSet<>(List.of(branchId)));
    }

    @Test
    void attributesAndGridsOfEachHeaderAreReadOnlyOncePerBuild() {
        service.build(headers.get(1L));

        // QĐ Cục (1) và QĐ Chi cục (2) được levelOf / node / vòng tìm nhánh dùng nhiều lần nhưng chỉ đọc DB một lần
        verify(workflow, times(1)).getAttrs(headers.get(1L));
        verify(workflow, times(1)).getAttrs(headers.get(2L));
        verify(workflow, times(1)).getGridAttrs(2L);
    }

    @Test
    void everyConfiguredLevelValueIsABranchRegardlessOfCaseOrSpaces() {
        DocDecisionTreeDto tree = service.build(headers.get(1L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("QD-CUC");
        assertThat(tree.getBranches()).extracting(b -> b.getDecisions().get(0).getDocNo())
                .containsExactly("QD-CC-4", "QD-CC-TEN", "QD-CC-LOWER", "QD-CC-SPACE");
    }

    @Test
    void openingAnyBranchLevelDecisionShowsParentChainAndAllSiblingBranches() {
        for (long id : new long[] {2L, 3L, 4L, 5L}) {
            DocDecisionTreeDto tree = service.build(headers.get(id));

            assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("QD-CUC");
            assertThat(tree.getBranches()).as("mở QĐ %d", id).hasSize(4);
        }
    }

    @Test
    void levelThatMerelyContainsAConfiguredValueIsNotABranch() {
        // "14" chứa "4" nhưng không bằng — chỉ so khớp nguyên giá trị
        DocDecisionTreeDto tree = service.build(headers.get(6L));

        assertThat(tree.getBranches()).isEmpty();
        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("QD-CUC", "QD-KHAC");
    }

    @Test
    void blankConfiguredValuesFallBackToGridModel() {
        exec.set("branch-level-values", "");

        DocDecisionTreeDto tree = service.build(headers.get(2L));

        assertThat(tree.getBranches()).isEmpty();
        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("QD-CUC", "QD-CC-4");
    }

    @Test
    void branchIsNamedByWarehouseWhenKnownAndByDocNoOtherwise() {
        branchOfDecision(2L, BRANCH_A);

        DocDecisionTreeDto tree = service.build(headers.get(2L));

        assertThat(tree.getBranches().get(0).getBranchUnitId()).isEqualTo(BRANCH_A);
        assertThat(tree.getBranches().get(0).getBranchName()).isEqualTo("Chi cục A");
        assertThat(tree.getBranches().get(1).getBranchUnitId()).isNull();
        assertThat(tree.getBranches().get(1).getBranchName()).isEqualTo("QD-CC-TEN");
    }

    @Test
    void documentsOfAnotherBranchAreDroppedFromBranchLevelDecision() {
        add(7L, "LXK", "LXK-A", null, 2L);
        add(8L, "LXK", "LXK-B", null, 2L);
        add(9L, "LXK", "LXK-C", null, 2L);
        branchOfDecision(2L, BRANCH_A);
        when(branchScope.branchesOf(headers.get(7L))).thenReturn(Set.of(BRANCH_A));
        when(branchScope.branchesOf(headers.get(8L))).thenReturn(Set.of(BRANCH_B));
        // 9: không suy được Chi cục ⇒ giữ

        DocDecisionTreeDto tree = service.build(headers.get(2L));

        assertThat(tree.getBranches().get(0).getDocs()).extracting(DocDecisionTreeDto.Doc::getDocNo)
                .containsExactly("LXK-A", "LXK-C");
    }

    @Test
    void documentKeepsAllBranchesAsSiblingsWhenOpenedFromItsBranchDecision() {
        add(7L, "LXK", "LXK-A", null, 3L);

        DocDecisionTreeDto tree = service.build(headers.get(7L));

        assertThat(tree.getChain()).extracting(DocDecisionTreeDto.Node::getDocNo).containsExactly("QD-CUC");
        assertThat(tree.getBranches()).hasSize(4);
        assertThat(tree.getBranches().get(1).getDocs()).extracting(DocDecisionTreeDto.Doc::getDocNo)
                .containsExactly("LXK-A");
    }
}
