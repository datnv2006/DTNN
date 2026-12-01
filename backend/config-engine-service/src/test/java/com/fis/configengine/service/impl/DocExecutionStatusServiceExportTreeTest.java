package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Trạng thái thực hiện của cây QĐ xuất: Kết thúc chỉ ở nhánh Chi cục (QĐ con không thừa hưởng mốc của QĐ cấp trên) và QĐ cấp
 * trên cộng dồn từ các QĐ Chi cục ĐÃ GẮN — Chi cục trong phụ lục mà không ra QĐ không tính; chưa có QĐ Chi cục nào gắn ⇒
 * không có trạng thái thực hiện (quyet-dinh-xuat-giao-nhiem-vu.md §6.2, 28/10/2026).
 */
class DocExecutionStatusServiceExportTreeTest {
    private TestExecConfig exec;

    private static final String DECISION = "DECISION";
    private static final String COMPLETED = AppConstants.ExecutionStatus.COMPLETED;

    private final Map<Long, DocHeader> headers = new HashMap<>();
    private final Map<Long, Long> parentOf = new HashMap<>();
    private final Map<String, DocAttr> attrs = new HashMap<>();
    private final Map<Long, Set<Long>> branchesOf = new HashMap<>();
    private final Set<Long> listed = new java.util.LinkedHashSet<>();

    private DocExecutionStatusService service;
    private DocWorkflowSupport workflow;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        DocCrossRefRepository crossRefRepo = mock(DocCrossRefRepository.class);
        DocHeaderRepository headerRepo = mock(DocHeaderRepository.class);
        DocAttrRepository attrRepo = mock(DocAttrRepository.class);

        when(crossRefRepo.findByLinkDocHeaderIdAndLinkType(anyLong(), eq(DECISION))).thenAnswer(i -> parentOf.entrySet().stream()
                .filter(e -> e.getValue().equals(i.<Long>getArgument(0)))
                .map(e -> DocCrossRef.builder().docHeaderId(e.getKey()).linkDocHeaderId(e.getValue()).linkType(DECISION).build())
                .toList());
        when(headerRepo.findAllById(anyCollection())).thenAnswer(i -> ((Collection<Long>) i.getArgument(0)).stream()
                .map(headers::get).filter(Objects::nonNull).toList());
        when(attrRepo.findByDocHeaderIdAndFieldKey(anyLong(), anyString()))
                .thenAnswer(i -> attrs.get(i.getArgument(0) + ":" + i.getArgument(1)));

        workflow = mock(DocWorkflowSupport.class);
        var branchScope = mock(DocBranchScope.class);
        when(branchScope.branchGridIds(org.mockito.ArgumentMatchers.any())).thenAnswer(i -> listed);
        when(branchScope.branchesOf(org.mockito.ArgumentMatchers.any(DocHeader.class)))
                .thenAnswer(i -> branchesOf.getOrDefault(i.<DocHeader>getArgument(0).getDocHeaderId(), Set.of()));
        var c = new DocExecutionCollaborators(crossRefRepo, headerRepo, workflow, branchScope);
        exec = c.exec;
        service = new DocExecutionStatusService(headerRepo, exec, attrRepo, mock(DocAttrService.class),
                mock(MessageHelper.class), workflow, branchScope, new com.fasterxml.jackson.databind.ObjectMapper(),
                c.replacement, c.basisLinks, c.branchKinds, c.stocktakeRules);
        exec.set("doc-type-codes", "QDXH");
        exec.set("finish-exempt-doc-types", "BCKQ");

        decision(1L, null, Set.of());
    }

    private void decision(Long id, Long parent, Set<Long> branches) {
        headers.put(id, DocHeader.builder().docHeaderId(id).docTypeCode("QDXH").docNo("QD-" + id).direction("EXPORT")
                .status(1).build());
        branchesOf.put(id, branches);
        if (parent != null) {
            parentOf.put(id, parent);
        }
    }

    private void finish(Long id) {
        attrs.put(id + ":EXEC_FINISHED_AT", DocAttr.builder().docHeaderId(id).fieldKey("EXEC_FINISHED_AT")
                .value("2026-10-20T08:00:00").build());
    }

    @Test
    void childDecisionDoesNotInheritFinishMarkOfParent() {
        decision(2L, 1L, Set.of(6L));
        finish(1L);

        assertThat(service.statusOf(headers.get(1L))).isEqualTo(COMPLETED);
        assertThat(service.statusOf(headers.get(2L))).isNotEqualTo(COMPLETED);
    }

    @Test
    void listedBranchWithoutDecisionDoesNotBlockParentCompletion() {
        listed.addAll(Set.of(6L, 7L));
        decision(2L, 1L, Set.of(6L));
        finish(2L);

        // Chi cục 7 có trong phụ lục nhưng không ra QĐ ⇒ không tính; QĐ Chi cục đã gắn (6) xong ⇒ cấp trên Hoàn thành
        assertThat(service.statusOf(headers.get(1L))).isEqualTo(COMPLETED);
    }

    @Test
    void upperDecisionWithoutAttachedBranchDecisionHasNoExecutionStatus() {
        branchLevelModel();
        level(1L, "2");

        assertThat(service.statusOf(headers.get(1L))).isNull();
    }

    @Test
    void upperChainWithoutBranchDecisionBelowHasNoExecutionStatus() {
        branchLevelModel();
        level(1L, "1");
        decision(2L, 1L, Set.of());
        level(2L, "2");

        // Bộ → Cục, chưa có QĐ Chi cục nào gắn ⇒ cả hai không có trạng thái thực hiện
        assertThat(service.statusOf(headers.get(2L))).isNull();
        assertThat(service.statusOf(headers.get(1L))).isNull();
    }

    @Test
    void upperDecisionGetsStatusOnceBranchDecisionIsAttached() {
        branchLevelModel();
        level(1L, "2");
        decision(2L, 1L, Set.of(6L));
        level(2L, "4");

        assertThat(service.statusOf(headers.get(2L))).isEqualTo(AppConstants.ExecutionStatus.NOT_STARTED);
        assertThat(service.statusOf(headers.get(1L))).isEqualTo(AppConstants.ExecutionStatus.NOT_STARTED);
    }

    private final Map<Long, Map<String, String>> levels = new HashMap<>();

    private void branchLevelModel() {
        exec.set("branch-level-field", "ISSUER_LEVEL");
        exec.set("branch-level-values", "4,Cấp Chi Cục");
        when(workflow.getAttrs(org.mockito.ArgumentMatchers.any(DocHeader.class)))
                .thenAnswer(i -> levels.getOrDefault(i.<DocHeader>getArgument(0).getDocHeaderId(), Map.of()));
    }

    private void level(Long id, String level) {
        levels.put(id, Map.of("ISSUER_LEVEL", level));
    }

    @Test
    void parentIsNotCompletedWhileAnotherListedBranchIsUnfinished() {
        listed.addAll(Set.of(6L, 7L));
        decision(2L, 1L, Set.of(6L));
        decision(3L, 1L, Set.of(7L));
        finish(2L);

        assertThat(service.statusOf(headers.get(1L))).isNotEqualTo(COMPLETED);
    }

    @Test
    void parentIsCompletedWhenEveryListedBranchHasFinishedDecision() {
        listed.addAll(Set.of(6L, 7L));
        decision(2L, 1L, Set.of(6L));
        decision(3L, 1L, Set.of(7L));
        finish(2L);
        finish(3L);

        assertThat(service.statusOf(headers.get(1L))).isEqualTo(COMPLETED);
    }

    @Test
    void parentWithoutAppendixKeepsRuleOfAllExistingChildren() {
        decision(2L, 1L, Set.of(6L));
        finish(2L);

        assertThat(service.statusOf(headers.get(1L))).isEqualTo(COMPLETED);
    }
}
