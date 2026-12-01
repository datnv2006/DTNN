package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** BC kiểm kê chỉ lập khi mọi BB kiểm kê của nhà kho đã Đã duyệt (0-thiet-ke-tong-quan.md §3.5.2). */
class DocStocktakeReportGuardTest {
    private final TestExecConfig exec = new TestExecConfig();

    private final DocFieldLinkSync linkSync = mock(DocFieldLinkSync.class);
    private final DocReplacementResolver replacement = mock(DocReplacementResolver.class);
    private final DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
    private final List<DocHeader> minutes = new ArrayList<>();
    private final Map<Long, Map<String, String>> attrs = new HashMap<>();
    private DocStocktakeReportGuard guard;

    private final DocHeader decision = DocHeader.builder().docHeaderId(1L).docNo("QD-KK").docTypeCode("QDNH")
            .direction("IMPORT").status(1).build();
    private final Map<String, String> report = Map.of("DECISION_NO", "QD-KK", "STOREHOUSE_ID", "16");

    @BeforeEach
    void setUp() {
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        DocApprovalStatusCatalog.Catalog catalog = mock(DocApprovalStatusCatalog.Catalog.class);
        when(replacement.catalog()).thenReturn(catalog);
        guard = new DocStocktakeReportGuard(linkSync, exec,
                new DocStocktakeRules(workflow, mock(DocBranchScope.class), exec, TestApDomain.withStocktake()),
                replacement, workflow, messages);
        exec.set("stocktake-report-doc-types", "BCKK_KCL,BCKK_DXXL");
        when(linkSync.linkValues(eq("BCKK_KCL"), eq("IMPORT"), any(), eq("DECISION")))
                .thenReturn(Map.of("Số QĐ kiểm kê", "QD-KK"));
        when(linkSync.findTargetDoc("IMPORT", "QD-KK", null)).thenReturn(Optional.of(decision));
        when(replacement.decisionChildren(1L)).thenReturn(minutes);
        when(workflow.getAttrs(any(DocHeader.class))).thenAnswer(i ->
                attrs.getOrDefault(i.<DocHeader>getArgument(0).getDocHeaderId(), Map.of()));
    }

    private void minutes(long id, String status, String storehouse) {
        minutes.add(DocHeader.builder().docHeaderId(id).docNo("BBKK-" + id).docTypeCode("BBKK").approvalStatus(status)
                .status(1).build());
        attrs.put(id, Map.of("STOREHOUSE_ID", storehouse));
    }

    @Test
    void reportNeedsAtLeastOneMinutesOfItsStorehouse() {
        minutes(5L, "DaDuyet", "17");

        assertThatThrownBy(() -> guard.validate("BCKK_KCL", "IMPORT", report, null))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.stocktakeReport.noMinutes");
    }

    @Test
    void reportIsBlockedWhileAMinutesOfTheStorehouseIsNotApproved() {
        minutes(5L, "DaDuyet", "16");
        minutes(6L, "ChoDuyet", "16");
        minutes(7L, "DuThao", "17"); // nhà kho khác — không tính

        assertThatThrownBy(() -> guard.validate("BCKK_KCL", "IMPORT", report, null))
                .isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.stocktakeReport.minutesNotApproved");
    }

    /** L-2: BB Từ chối đã được thay bằng bản Nhân bản Đã duyệt — không chặn lưu BC kiểm kê của nhà kho. */
    @Test
    void rejectedMinutesAreIgnoredLikeCancelledOnes() {
        minutes(5L, "TuChoi", "16");
        minutes(6L, "DaDuyet", "16");

        assertThatCode(() -> guard.validate("BCKK_KCL", "IMPORT", report, null)).doesNotThrowAnyException();

        minutes.remove(1);
        assertThatThrownBy(() -> guard.validate("BCKK_KCL", "IMPORT", report, null))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.stocktakeReport.noMinutes");
    }

    @Test
    void cancelledMinutesAreIgnoredAndOtherDocTypesAreNotChecked() {
        minutes(5L, "DaDuyet", "16");
        minutes(6L, "DaHuy", "16");

        assertThatCode(() -> guard.validate("BCKK_KCL", "IMPORT", report, null)).doesNotThrowAnyException();
        assertThatCode(() -> guard.validate("PNK", "IMPORT", report, null)).doesNotThrowAnyException();
        assertThatCode(() -> guard.validate("BCKK_KCL", "EXPORT", report, null)).doesNotThrowAnyException();
    }
    // ---- Vòng 8 Q9: nhánh đã có BC kiểm kê Chờ duyệt / Đã duyệt thì không lập thêm BB kiểm kê ----

    @Test
    void newMinutesAreBlockedOnceTheBranchHasAReport() {
        Map<String, String> bbkk = Map.of("DECISION_NO", "QD-KK", "STOREHOUSE_ID", "17");
        when(linkSync.linkValues(eq("BBKK"), eq("IMPORT"), any(), eq("DECISION"))).thenReturn(Map.of("Số QĐ", "QD-KK"));
        DocHeader kcl = DocHeader.builder().docHeaderId(9L).docNo("BCKK-9").docTypeCode("BCKK_KCL")
                .approvalStatus("ChoDuyet").status(1).build();
        minutes.add(kcl);
        DocBranchKinds kinds = mock(DocBranchKinds.class);
        DocBranchScope scope = mock(DocBranchScope.class);
        ReflectionTestUtils.setField(guard, "branchKinds", kinds);
        ReflectionTestUtils.setField(guard, "branchScope", scope);
        when(scope.branchesOf(eq(bbkk), any(), any())).thenReturn(java.util.Set.of(10L));
        when(scope.branchesOf(kcl)).thenReturn(java.util.Set.of(10L));

        assertThatCode(() -> guard.requireNoReportYet("BBKK", "IMPORT", bbkk, Map.of(), null, null))
                .doesNotThrowAnyException();

        when(kinds.on(DocBranchKinds.Rule.STOCKTAKE_LOCK_AFTER_REPORT)).thenReturn(true);
        assertThatThrownBy(() -> guard.requireNoReportYet("BBKK", "IMPORT", bbkk, Map.of(), null, null))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.stocktake.reportExists");
        // Sửa BB đã có, BC của Chi cục khác, BC Từ chối: không chặn
        assertThatCode(() -> guard.requireNoReportYet("BBKK", "IMPORT", bbkk, Map.of(), null, 3L))
                .doesNotThrowAnyException();
        when(scope.branchesOf(kcl)).thenReturn(java.util.Set.of(20L));
        assertThatCode(() -> guard.requireNoReportYet("BBKK", "IMPORT", bbkk, Map.of(), null, null))
                .doesNotThrowAnyException();
        when(scope.branchesOf(kcl)).thenReturn(java.util.Set.of(10L));
        kcl.setApprovalStatus("TuChoi");
        assertThatCode(() -> guard.requireNoReportYet("BBKK", "IMPORT", bbkk, Map.of(), null, null))
                .doesNotThrowAnyException();
    }
}
