package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Loại BB kiểm kê, lưới kết quả và nhãn QĐ kiểm kê / xử lý chênh lệch đọc từ AP_DOMAIN IMPORT_STOCKTAKE_*, không còn hằng. */
class DocStocktakeRulesConfigTest {

    private final DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
    private final DocBranchScope scope = mock(DocBranchScope.class);

    private DocStocktakeRules rules(TestApDomain catalog) {
        return new DocStocktakeRules(workflow, scope, TestExecConfig.seeded(), catalog);
    }

    @Test
    void stocktakeDocTypeAndApprovalFollowTheCatalog() {
        var rules = rules(TestApDomain.withStocktake());
        assertThat(rules.isStocktake("BBKK")).isTrue();
        assertThat(rules.isStocktake("BBKK2")).isFalse();
        assertThat(rules.stocktakeDocTypes()).containsExactly("BBKK");
        assertThat(rules.isApprovedStocktake("BBKK", "DaDuyet")).isTrue();
        assertThat(rules.isApprovedStocktake("BBKK", "DuThao")).isFalse();
    }

    @Test
    void anotherDocTypeCodeWorksWithoutCodeChange() {
        var rules = rules(new TestApDomain().add("IMPORT_STOCKTAKE_DOC_TYPE", "BBKK_MOI", null, "KQ"));
        assertThat(rules.isStocktake("BBKK_MOI")).isTrue();
        assertThat(rules.isStocktake("BBKK")).isFalse();
    }

    @Test
    void emptyCatalogTurnsTheRulesOff() {
        var rules = rules(new TestApDomain());
        assertThat(rules.isStocktake("BBKK")).isFalse();
        assertThat(rules.isInspectionDecision(Map.of("DECISION_KIND", "QĐ kiểm kê từ Cục"))).isFalse();
        assertThat(rules.isResolution(DocHeader.builder().approvalStatus("DaDuyet").build(),
                Map.of("DECISION_KIND", "QĐ xử lý chênh lệch kiểm kê"), null)).isFalse();
    }

    @Test
    void inspectionAndResolutionLabelsComeFromTheCatalogIncludingBothResolutionSpellings() {
        var rules = rules(TestApDomain.withStocktake());
        assertThat(rules.isInspectionDecision(Map.of("DECISION_KIND", "QĐ kiểm kê từ Cục"))).isTrue();
        assertThat(rules.isInspectionDecision(Map.of("DECISION_KIND", "QĐ kiểm kê định kỳ/đột xuất"))).isTrue();
        assertThat(rules.isInspectionDecision(Map.of("DECISION_KIND", "QĐ nhập kho"))).isFalse();
        var approved = DocHeader.builder().approvalStatus("DaDuyet").build();
        assertThat(rules.isResolution(approved, Map.of("DECISION_KIND", "QĐ xử lý chênh lệch kiểm kê"), null)).isTrue();
        assertThat(rules.isResolution(approved, Map.of("DECISION_KIND", "Quyết định xử lý chênh lệch kiểm kê"), null)).isTrue();
        assertThat(rules.isResolution(DocHeader.builder().approvalStatus("DuThao").build(),
                Map.of("DECISION_KIND", "QĐ xử lý chênh lệch kiểm kê"), null)).isFalse();
    }

    @Test
    void differenceIsReadFromTheConfiguredResultGrid() {
        var rules = rules(TestApDomain.withStocktake());
        grid(1L, "STOCKTAKE_RESULT");
        assertThat(rules.diffOf(List.of(1L)).difference()).isTrue();
        grid(2L, "OTHER_GRID");
        assertThat(rules.diffOf(List.of(2L)).known()).isFalse();
    }

    private void grid(Long id, String gridKey) {
        when(workflow.getGridAttrs(id)).thenReturn(Map.of(gridKey, List.of(Map.of("ACTUAL_QTY", "11", "BOOK_QTY", "10"))));
    }
}
