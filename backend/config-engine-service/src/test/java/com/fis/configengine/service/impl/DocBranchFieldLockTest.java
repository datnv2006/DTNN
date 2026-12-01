package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Khoá ô Số QĐ khi mở chứng từ từ danh sách (phase H, BA chốt vòng 8 Q3): {@code /render} trả các trường liên kết vai
 * DECISION đang có giá trị của chứng từ nhập đã có mã nhánh, khi luật {@code BRANCH_KEY_LOCK} bật. Chiều xuất không khoá.
 */
class DocBranchFieldLockTest {

    private final DocBranchKinds kinds = mock(DocBranchKinds.class);
    private final DocFieldLinkSync links = mock(DocFieldLinkSync.class);
    private final DocBranchFieldLock lock = new DocBranchFieldLock(kinds, links);
    private final Map<String, String> attrs = Map.of("DECISION_NO", "QD-1");

    private static DocHeader doc(String direction, String branchKey) {
        DocHeader h = new DocHeader();
        h.setDocHeaderId(9L);
        h.setDocTypeCode("ANY_DOC");
        h.setDirection(direction);
        h.setBranchKey(branchKey);
        return h;
    }

    @Test
    void importDocumentWithABranchKeyLocksItsDecisionLinkFields() {
        when(kinds.on(DocBranchKinds.Rule.BRANCH_KEY_LOCK)).thenReturn(true);
        when(links.linkFieldKeys("ANY_DOC", "IMPORT", attrs, "DECISION")).thenReturn(List.of("DECISION_NO"));

        assertThat(lock.lockedFields(doc("IMPORT", "12:6"), attrs)).containsExactly("DECISION_NO");
    }

    @Test
    void unissuedImportDecisionKeepsItsBasisEditable() {
        // QDNH Dự thảo (vd 7008 — bản thay thế đã có mã nhánh) vẫn đổi được Số văn bản căn cứ; đã duyệt thì khoá như cũ
        when(kinds.on(DocBranchKinds.Rule.BRANCH_KEY_LOCK)).thenReturn(true);
        when(links.linkFieldKeys("QDNH", "IMPORT", attrs, "DECISION")).thenReturn(List.of("DECISION_NO"));
        DocHeader draft = doc("IMPORT", "382:112");
        draft.setDocTypeCode("QDNH");
        draft.setApprovalStatus("DuThao");

        assertThat(lock.lockedFields(draft, attrs)).isEmpty();
        draft.setApprovalStatus("TuChoi");
        assertThat(lock.lockedFields(draft, attrs)).isEmpty();
        draft.setApprovalStatus("DaDuyet");
        assertThat(lock.lockedFields(draft, attrs)).containsExactly("DECISION_NO");
    }

    @Test
    void nothingIsLockedForExportWithoutKeyOrWhenTheRuleIsOff() {
        when(kinds.on(DocBranchKinds.Rule.BRANCH_KEY_LOCK)).thenReturn(true);
        assertThat(lock.lockedFields(doc("EXPORT", "12:6"), attrs)).isEmpty();
        assertThat(lock.lockedFields(doc("IMPORT", null), attrs)).isEmpty();
        assertThat(lock.lockedFields(doc("IMPORT", " "), attrs)).isEmpty();

        when(kinds.on(DocBranchKinds.Rule.BRANCH_KEY_LOCK)).thenReturn(false);
        assertThat(lock.lockedFields(doc("IMPORT", "12:6"), attrs)).isEmpty();
        verify(links, never()).linkFieldKeys(any(), any(), any(), any());
    }
}
