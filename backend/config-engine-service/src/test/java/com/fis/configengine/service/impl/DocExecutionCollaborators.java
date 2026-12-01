package com.fis.configengine.service.impl;

import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Dựng 4 bộ phụ trợ của {@link DocExecutionStatusService} / {@link DocDecisionTreeService} bằng instance THẬT từ các
 * mock repo của test — hành vi đang kiểm vẫn là thật. Chỉ {@link JdbcTemplate} và {@link DocFieldLinkSync} là mock
 * (cần DB): danh mục AP_DOMAIN rỗng ⇒ không có loại văn bản mở nhánh khai sẵn, trạng thái duyệt hết hạn rỗng.
 * Khoá cấu hình luồng thực hiện = bộ đã seed AP_DOMAIN ({@link TestExecConfig#seeded()}).
 */
final class DocExecutionCollaborators {

    final DocReplacementResolver replacement;
    final DocBasisLinks basisLinks;
    final DocBranchKinds branchKinds;
    final DocStocktakeRules stocktakeRules;
    final DocSerialProgress serialProgress;
    /** Cấu hình luồng thực hiện dùng chung — test đổi giá trị bằng {@code exec.set(khoá, giá trị)}. */
    final TestExecConfig exec = seededWithoutDecisionTree();

    /**
     * Bộ khoá đã seed, trừ nhóm khoá riêng của cây / trạng thái thực hiện (mô hình lưới, chưa bật branch-level-*) — mỗi test
     * tự {@code exec.set} khoá nó cần, như trước khi cấu hình chuyển sang AP_DOMAIN.
     */
    private static TestExecConfig seededWithoutDecisionTree() {
        TestExecConfig exec = TestExecConfig.seeded();
        for (String key : new String[]{"doc-type-codes", "branch-level-field", "branch-level-values", "anchor-doc-kinds",
                "self-branch-kinds", "basis-only-kinds", "finish-exempt-doc-types", "legacy-start-before"}) {
            exec.set(key, "");
        }
        return exec;
    }

    DocExecutionCollaborators(DocCrossRefRepository crossRefRepo, DocHeaderRepository headerRepo,
                              DocWorkflowSupport workflow, DocBranchScope branchScope) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DocApprovalStatusCatalog statuses = new DocApprovalStatusCatalog(jdbc);
        basisLinks = new DocBasisLinks(jdbc, exec, crossRefRepo, headerRepo, workflow, mock(DocFieldLinkSync.class), statuses);
        replacement = new DocReplacementResolver(crossRefRepo, headerRepo, branchScope, workflow, statuses, basisLinks);
        branchKinds = new DocBranchKinds(jdbc, exec);
        stocktakeRules = new DocStocktakeRules(workflow, branchScope, exec, TestApDomain.withStocktake());
        com.fis.core.helper.MessageHelper messages = mock(com.fis.core.helper.MessageHelper.class);
        when(messages.getMessage(org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(i -> i.getArgument(0));
        serialProgress = new DocSerialProgress(workflow, exec, headerRepo, messages);
    }
}
