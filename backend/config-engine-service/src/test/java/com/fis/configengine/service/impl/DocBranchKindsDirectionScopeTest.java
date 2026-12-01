package com.fis.configengine.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Luật / loại chứng từ khai THEO CHIỀU ở AP_DOMAIN (VALUE = danh sách chiều): luật theo chiều chỉ bật cho chiều ghi trong
 * VALUE; loại lập nhiều bản có VALUE là tên chiều chỉ áp chiều đó, VALUE cũ ({@code 1}) áp mọi chiều.
 */
class DocBranchKindsDirectionScopeTest {

    private final List<String[]> rows = new ArrayList<>();
    private DocBranchKinds kinds;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(i -> rows);
        kinds = new DocBranchKinds(jdbc, TestExecConfig.seeded());
    }

    private void row(String type, String code, String value) {
        rows.add(new String[]{type, code, value});
    }

    @Test
    void directionalRuleIsOnOnlyForDirectionsListedInValue() {
        row("IMPORT_BRANCH_RULE", "FINISHED_BRANCH_READ_ONLY", "EXPORT");
        row("IMPORT_BRANCH_RULE", "OVERDUE_BRANCH_READ_ONLY", "export, import");

        assertThat(kinds.onFor(DocBranchKinds.Rule.FINISHED_BRANCH_READ_ONLY, "EXPORT")).isTrue();
        assertThat(kinds.onFor(DocBranchKinds.Rule.FINISHED_BRANCH_READ_ONLY, "IMPORT")).isFalse();
        assertThat(kinds.onFor(DocBranchKinds.Rule.OVERDUE_BRANCH_READ_ONLY, "IMPORT")).isTrue();
    }

    @Test
    void directionalRuleWithoutDirectionInValueOrMissingIsOff() {
        row("IMPORT_BRANCH_RULE", "FINISHED_BRANCH_READ_ONLY", "1");

        assertThat(kinds.onFor(DocBranchKinds.Rule.FINISHED_BRANCH_READ_ONLY, "EXPORT")).isFalse();
        assertThat(kinds.onFor(DocBranchKinds.Rule.OVERDUE_BRANCH_READ_ONLY, "EXPORT")).isFalse();
        assertThat(kinds.onFor(DocBranchKinds.Rule.FINISHED_BRANCH_READ_ONLY, null)).isFalse();
        // luật cũ (không theo chiều) vẫn đọc như trước
        assertThat(kinds.on(DocBranchKinds.Rule.FINISHED_BRANCH_READ_ONLY)).isTrue();
    }

    @Test
    void multiRecordDocTypeScopedByDirectionValue() {
        row("IMPORT_MULTI_RECORD_DOC_TYPE", "PXK", "1");
        row("IMPORT_MULTI_RECORD_DOC_TYPE", "BBLM", "EXPORT");

        assertThat(kinds.multiRecordDocTypes("EXPORT")).containsExactly("BBLM", "PXK");
        assertThat(kinds.multiRecordDocTypes("IMPORT")).containsExactly("PXK");
        assertThat(kinds.multiRecordDocTypes()).containsExactly("BBLM", "PXK");
    }
}
