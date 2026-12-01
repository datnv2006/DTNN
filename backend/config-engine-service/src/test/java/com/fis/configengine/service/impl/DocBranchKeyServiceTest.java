package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Mã nhánh lưu riêng (vòng 8 Q3, vòng 9 Q1): văn bản thay thế chép mã bản bị thay; chứng từ chép mã Quyết định căn cứ; còn
 * lại suy theo cây. Đã có mã thì không tính lại; đổi sang QĐ nhánh khác thì chặn (khi bật). Một bản / nhánh và Nhân bản.
 */
class DocBranchKeyServiceTest {

    private final Map<Long, DocHeader> headers = new HashMap<>();
    private DocHeaderRepository repo;
    private DocReplacementResolver replacement;
    private DocBasisLinks basisLinks;
    private DocDecisionTreeService tree;
    private DocBranchKinds kinds;
    private DocBranchScope branchScope;
    private DocBranchKeyService service;

    @BeforeEach
    void setUp() {
        repo = mock(DocHeaderRepository.class);
        replacement = mock(DocReplacementResolver.class);
        basisLinks = mock(DocBasisLinks.class);
        tree = mock(DocDecisionTreeService.class);
        kinds = mock(DocBranchKinds.class);
        branchScope = mock(DocBranchScope.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        when(repo.findActiveById(anyLong())).thenAnswer(i -> Optional.ofNullable(headers.get(i.<Long>getArgument(0))));
        when(replacement.catalog()).thenReturn(new DocApprovalStatusCatalog.Catalog(Set.of("HetHieuLuc"), Map.of(), 0));
        when(tree.isDecision(any())).thenAnswer(i -> "QDNH".equals(i.<DocHeader>getArgument(0).getDocTypeCode()));
        when(tree.branchKeyOf(any())).thenReturn(Optional.empty());
        service = new DocBranchKeyService(repo, replacement, basisLinks, tree, kinds, branchScope, messages);
    }

    private DocHeader add(Long id, String type, String direction, String key) {
        DocHeader h = DocHeader.builder().docHeaderId(id).docTypeCode(type).docNo(type + "-" + id).direction(direction)
                .status(1).approvalStatus("DaDuyet").branchKey(key).build();
        headers.put(id, h);
        return h;
    }

    @Test
    void replacingDocumentCopiesTheKeyOfTheReplacedOne() {
        add(4L, "QDNH", "IMPORT", "3:10");
        DocHeader replacing = add(14L, "QDNH", "IMPORT", null);
        when(replacement.replacedIdsOf(14L)).thenReturn(List.of(4L));
        when(tree.branchKeyOf(replacing)).thenReturn(Optional.of("13:10"));

        service.assign(replacing);

        assertThat(replacing.getBranchKey()).isEqualTo("3:10");
        verify(repo).save(replacing);
    }

    @Test
    void documentCopiesTheKeyOfItsBranchDecisionThenFallsBackToTheTree() {
        add(4L, "QDNH", "IMPORT", "3:10");
        add(5L, "PNK", "IMPORT", "9:99");
        DocHeader doc = add(6L, "LNK", "IMPORT", null);
        when(basisLinks.parentIds(6L)).thenReturn(List.of(5L, 4L));

        service.assign(doc);
        assertThat(doc.getBranchKey()).isEqualTo("3:10");

        DocHeader other = add(7L, "LNK", "IMPORT", null);
        when(tree.branchKeyOf(other)).thenReturn(Optional.of("3:20"));
        service.assign(other);
        assertThat(other.getBranchKey()).isEqualTo("3:20");
    }

    @Test
    void exportDocumentsAndDocumentsWithAKeyAreLeftAlone() {
        DocHeader export = add(8L, "PXK", "EXPORT", null);
        DocHeader keyed = add(9L, "PNK", "IMPORT", "3:10");
        when(tree.branchKeyOf(any())).thenReturn(Optional.of("1:1"));

        service.assign(export);
        service.assign(keyed);

        assertThat(export.getBranchKey()).isNull();
        assertThat(keyed.getBranchKey()).isEqualTo("3:10");
        verify(repo, never()).save(any());
    }

    @Test
    void treeFailureDoesNotBlockSaving() {
        DocHeader doc = add(6L, "LNK", "IMPORT", null);
        when(tree.branchKeyOf(doc)).thenThrow(new IllegalStateException("boom"));

        assertThatCode(() -> service.assign(doc)).doesNotThrowAnyException();
        assertThat(doc.getBranchKey()).isNull();
    }

    @Test
    void changingTheDecisionToAnotherBranchIsRejectedWhenEnabled() {
        add(4L, "QDNH", "IMPORT", "3:20");
        DocHeader doc = add(6L, "LNK", "IMPORT", "3:10");
        when(basisLinks.parentIds(6L)).thenReturn(List.of(4L));

        assertThatCode(() -> service.requireSameBranch(doc)).doesNotThrowAnyException();

        when(kinds.on(DocBranchKinds.Rule.BRANCH_KEY_LOCK)).thenReturn(true);
        assertThatThrownBy(() -> service.requireSameBranch(doc)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.validation.branchKey.changed");

        headers.get(4L).setBranchKey("3:10");
        assertThatCode(() -> service.requireSameBranch(doc)).doesNotThrowAnyException();
    }

    @Test
    void unissuedDecisionWithoutChildrenIsRekeyedInsteadOfRejected() {
        when(kinds.on(DocBranchKinds.Rule.BRANCH_KEY_LOCK)).thenReturn(true);
        DocHeader draft = add(6L, "QDNH", "IMPORT", "3:10");
        draft.setApprovalStatus("DuThao");
        when(tree.branchKeyOf(draft)).thenReturn(Optional.of("13:10"));
        when(replacement.directChildren(6L)).thenReturn(List.of());

        assertThatCode(() -> service.requireSameBranch(draft)).doesNotThrowAnyException();
        assertThat(draft.getBranchKey()).isEqualTo("13:10");
        verify(repo).save(draft);
    }

    @Test
    void unissuedReplacementSwitchingToAnotherReplacedDecisionTakesItsKey() {
        // 8624: bản thay thế Dự thảo đổi sang thay QĐ khác (đã có LNK/PNK) — con của bản bị thay không chặn
        when(kinds.on(DocBranchKinds.Rule.BRANCH_KEY_LOCK)).thenReturn(true);
        add(4L, "QDNH", "IMPORT", "20:6");
        DocHeader draft = add(6L, "QDNH", "IMPORT", "10:6");
        draft.setApprovalStatus("DuThao");
        when(replacement.replacedIdsOf(6L)).thenReturn(List.of(4L));
        when(replacement.decisionChildren(6L)).thenReturn(List.of(add(7L, "LNK", "IMPORT", "20:6")));
        when(replacement.directChildren(6L)).thenReturn(List.of());

        assertThatCode(() -> service.requireSameBranch(draft)).doesNotThrowAnyException();
        assertThat(draft.getBranchKey()).isEqualTo("20:6");
    }

    @Test
    void unissuedDecisionWithChildrenOrApprovedDecisionIsStillRejected() {
        when(kinds.on(DocBranchKinds.Rule.BRANCH_KEY_LOCK)).thenReturn(true);
        DocHeader draft = add(6L, "QDNH", "IMPORT", "3:10");
        draft.setApprovalStatus("DuThao");
        when(tree.branchKeyOf(draft)).thenReturn(Optional.of("13:10"));
        when(replacement.directChildren(6L)).thenReturn(List.of(add(7L, "LNK", "IMPORT", "3:10")));

        assertThatThrownBy(() -> service.requireSameBranch(draft)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.validation.branchKey.changed");

        when(replacement.directChildren(6L)).thenReturn(List.of());
        draft.setApprovalStatus("DaDuyet");
        assertThatThrownBy(() -> service.requireSameBranch(draft)).isInstanceOf(ValidationException.class);
        assertThat(draft.getBranchKey()).isEqualTo("3:10");
    }

    @Test
    void onlyOneValidDocumentPerBranchForConfiguredTypes() {
        DocHeader report = add(20L, "BCKQ", "IMPORT", "3:10");
        report.setApprovalStatus("DuThao");
        DocHeader rejected = add(21L, "BCKQ", "IMPORT", "3:10");
        rejected.setApprovalStatus("TuChoi");
        DocHeader expired = add(22L, "BCKQ", "IMPORT", "3:10");
        expired.setApprovalStatus("HetHieuLuc");
        when(repo.findByDocTypeCodeAndBranchKeyAndStatus("BCKQ", "3:10", 1)).thenReturn(List.of(report, rejected, expired));

        assertThatCode(() -> service.requireOnePerBranch(report)).doesNotThrowAnyException();

        when(kinds.onePerBranch("BCKQ")).thenReturn(true);
        assertThatCode(() -> service.requireOnePerBranch(report)).doesNotThrowAnyException();

        DocHeader second = add(23L, "BCKQ", "IMPORT", "3:10");
        when(repo.findByDocTypeCodeAndBranchKeyAndStatus("BCKQ", "3:10", 1))
                .thenReturn(List.of(report, rejected, expired, second));
        assertThatThrownBy(() -> service.requireOnePerBranch(second)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.validation.onePerBranch");
    }

    @Test
    void onePerBranchWithoutKeyComparesSiblingsOfTheSameDecisionAndChiCuc() {
        when(kinds.onePerBranch("BCKQ")).thenReturn(true);
        DocHeader first = add(20L, "BCKQ", "IMPORT", null);
        DocHeader otherBranch = add(21L, "BCKQ", "IMPORT", null);
        DocHeader doc = add(22L, "BCKQ", "IMPORT", null);
        when(basisLinks.parentIds(22L)).thenReturn(List.of(4L));
        when(replacement.decisionChildren(4L)).thenReturn(List.of(first, otherBranch, doc));
        when(branchScope.branchesOf(first)).thenReturn(Set.of(10L));
        when(branchScope.branchesOf(otherBranch)).thenReturn(Set.of(20L));
        when(branchScope.branchesOf(doc)).thenReturn(Set.of(20L));

        assertThatThrownBy(() -> service.requireOnePerBranch(doc)).isInstanceOf(ValidationException.class);

        otherBranch.setApprovalStatus("DaHuy");
        assertThatCode(() -> service.requireOnePerBranch(doc)).doesNotThrowAnyException();
    }

    @Test
    void onePerBranchTypeIsClonedOnlyFromRejectedOrCancelled() {
        DocHeader source = add(20L, "BCKQ", "IMPORT", "3:10");
        assertThatCode(() -> service.requireCloneAllowed(source)).doesNotThrowAnyException();

        when(kinds.onePerBranch("BCKQ")).thenReturn(true);
        assertThatThrownBy(() -> service.requireCloneAllowed(source)).isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.clone.onePerBranch");
        source.setApprovalStatus("TuChoi");
        assertThatCode(() -> service.requireCloneAllowed(source)).doesNotThrowAnyException();
        source.setApprovalStatus("DaHuy");
        assertThatCode(() -> service.requireCloneAllowed(source)).doesNotThrowAnyException();
        DocHeader export = add(30L, "BCKQ", "EXPORT", null);
        assertThatCode(() -> service.requireCloneAllowed(export)).doesNotThrowAnyException();
    }

    @Test
    void cloneLockedFlagFollowsTheSameRuleForTheButton() {
        DocHeader source = add(20L, "BCKQ", "IMPORT", "3:10");
        assertThat(service.cloneLocked(source)).isFalse();

        when(kinds.onePerBranch("BCKQ")).thenReturn(true);
        assertThat(service.cloneLocked(source)).isTrue();
        source.setApprovalStatus("TuChoi");
        assertThat(service.cloneLocked(source)).isFalse();
        source.setApprovalStatus("DaHuy");
        assertThat(service.cloneLocked(source)).isFalse();
        // Chiều xuất không áp — Nhân bản như cũ
        assertThat(service.cloneLocked(add(30L, "BCKQ", "EXPORT", null))).isFalse();
    }

    @Test
    void backfillWalksOldImportDocumentsAfterTheCursor() {
        DocHeader a = add(6L, "LNK", "IMPORT", null);
        DocHeader b = add(7L, "PNK", "IMPORT", null);
        when(repo.findByDirectionAndStatusAndBranchKeyIsNullAndDocHeaderIdGreaterThanOrderByDocHeaderIdAsc(
                eq("IMPORT"), eq(1), eq(5L), any(Pageable.class))).thenReturn(List.of(a, b));
        when(tree.branchKeyOf(a)).thenReturn(Optional.of("3:10"));

        DocBranchKeyService.BackfillResult result = service.backfill(5L, 50);

        assertThat(result).isEqualTo(new DocBranchKeyService.BackfillResult(2, 1, 7L));
        assertThat(a.getBranchKey()).isEqualTo("3:10");
        assertThat(b.getBranchKey()).isNull();
    }
}
