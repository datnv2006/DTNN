package com.fis.configengine.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Văn bản thay thế (quan-ly-van-ban.md §Ràng buộc khi lưu mục 3, 0-thiet-ke-tong-quan.md §4.3.2): cùng Loại văn bản ·
 * Số văn bản căn cứ · Đơn vị ban hành đã có bản Đã duyệt ⇒ phải chọn Văn bản bị thay thế; có bản Chờ duyệt ⇒ không gửi
 * duyệt; bản thay Đã duyệt ⇒ bản cũ Hết hiệu lực trừ QĐ có lưới Chi cục.
 */
class DocReplacementGuardTest {
    private final TestExecConfig exec = TestExecConfig.seeded();

    private static final String GNV = "Quyết định giao nhiệm vụ nhập hàng cho các điểm kho";

    private NamedParameterJdbcTemplate jdbc;
    private DocReplacementResolver resolver;
    private DocBranchScope branchScope;
    private DocWorkflowSupport workflow;
    private DocHeaderRepository headers;
    private DocReplacementGuard guard;

    @BeforeEach
    void setUp() {
        jdbc = mock(NamedParameterJdbcTemplate.class);
        resolver = mock(DocReplacementResolver.class);
        branchScope = mock(DocBranchScope.class);
        workflow = mock(DocWorkflowSupport.class);
        headers = mock(DocHeaderRepository.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any(Object[].class)))
                .thenAnswer(i -> i.getArgument(0) + ":" + i.getArgument(1));
        when(jdbc.queryForList(anyString(), anyMap())).thenReturn(List.of());
        guard = new DocReplacementGuard(jdbc, exec, resolver, branchScope, workflow, headers, messages);
    }

    private static Map<String, String> attrs(String kind, String replaced) {
        Map<String, String> m = new HashMap<>(Map.of("DECISION_KIND", kind, "DECISION_NO", "QD-CUC-1",
                "ISSUING_ORG_NAME", "Chi cục Dự trữ Hà Nội"));
        if (replaced != null) {
            m.put("REPLACED_DOC_NO", replaced);
        }
        return m;
    }

    private void sameKey(String status, String docNo) {
        when(jdbc.queryForList(anyString(), argThat((Map<String, ?> p) -> p != null
                && List.of(status).equals(p.get("statuses"))))).thenReturn(List.of(Map.of("DOC_NO", docNo)));
    }

    @Test
    void secondDocWithSameBranchKeyNeedsTheReplacedDocument() {
        sameKey(AppConstants.ApprovalStatus.APPROVED, "QD-CC-1");

        Map<String, String> noReplacement = attrs(GNV, null);
        assertThatThrownBy(() -> guard.validateSave("QDNH", "IMPORT", null, noReplacement))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.replacement.required:QD-CC-1");
        assertThatCode(() -> guard.validateSave("QDNH", "IMPORT", null, attrs(GNV, "QD-CC-1")))
                .doesNotThrowAnyException();
        verify(jdbc).queryForList(anyString(), argThat((Map<String, ?> p) -> p != null && Set.of(GNV).equals(p.get("kinds"))
                && List.of("QD-CUC-1").equals(p.get("bases")) && "Chi cục Dự trữ Hà Nội".equals(p.get("issuer"))
                && Long.valueOf(-1L).equals(p.get("self"))));
    }

    @Test
    void ruleOnlyAppliesToImportDecisionsWithBasisOfConfiguredKinds() {
        sameKey(AppConstants.ApprovalStatus.APPROVED, "QD-X");

        assertThatCode(() -> guard.validateSave("QDNH", "IMPORT", null,
                attrs("Quyết định giao chỉ tiêu kế hoạch nhập hàng", null))).doesNotThrowAnyException();
        assertThatCode(() -> guard.validateSave("QDNH", "EXPORT", null, attrs(GNV, null))).doesNotThrowAnyException();
        assertThatCode(() -> guard.validateSave("LNK", "IMPORT", null, attrs(GNV, null))).doesNotThrowAnyException();
        Map<String, String> noBasis = attrs("QĐ kiểm kê định kỳ/đột xuất", null);
        noBasis.remove("DECISION_NO");
        assertThatCode(() -> guard.validateSave("QDNH", "IMPORT", null, noBasis)).doesNotThrowAnyException();
    }

    @Test
    void submitIsBlockedWhileAnotherDocWithTheSameKeyIsPending() {
        sameKey(AppConstants.ApprovalStatus.PENDING, "QD-CC-2");
        DocHeader doc = DocHeader.builder().docHeaderId(8L).docTypeCode("QDNH").direction("IMPORT").build();

        Map<String, String> gnvAttrs = attrs(GNV, null);

        assertThatThrownBy(() -> guard.validateSubmit(doc, gnvAttrs))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.replacement.pendingExists:QD-CC-2");
    }

    @Test
    void approvedReplacementExpiresTheOldDecisionButNotABranchRoot() {
        when(resolver.catalog()).thenReturn(new DocApprovalStatusCatalog.Catalog(Set.of("HetHieuLuc"), Map.of(), 0L));
        when(resolver.replacedIdsOf(20L)).thenReturn(List.of(10L, 11L));
        DocHeader oldChiCuc = DocHeader.builder().docHeaderId(10L).docNo("QD-CC-1").approvalStatus("DaDuyet").build();
        DocHeader oldCuc = DocHeader.builder().docHeaderId(11L).docNo("QD-CUC-0").approvalStatus("DaDuyet").build();
        when(headers.findActiveById(10L)).thenReturn(Optional.of(oldChiCuc));
        when(headers.findActiveById(11L)).thenReturn(Optional.of(oldCuc));
        Map<String, List<Map<String, String>>> cucGrid = Map.of("ALLOCATION", List.of(Map.of("BRANCH_UNIT_ID", "3")));
        when(workflow.getGridAttrs(11L)).thenReturn(cucGrid);
        when(workflow.getGridAttrs(10L)).thenReturn(Map.of());
        when(branchScope.branchGridIds(cucGrid)).thenReturn(Set.of(3L));
        when(branchScope.branchGridIds(Map.of())).thenReturn(Set.of());

        guard.onApproved(DocHeader.builder().docHeaderId(20L).docTypeCode("QDNH").docNo("QD-CC-2").build());

        assertThat(oldChiCuc.getApprovalStatus()).isEqualTo("HetHieuLuc");
        assertThat(oldCuc.getApprovalStatus()).isEqualTo("DaDuyet");
        verify(headers).save(oldChiCuc);
        verify(headers, never()).save(oldCuc);
    }

    @Test
    void approvedReplacementKeepsTheOldDecisionApprovedWhenItsTypeKeepsApproved() {
        // md nhập 30/10/2026 (quan-ly-van-ban.md:30, 212, 232): bản bị thay thế giữ Đã duyệt, không còn Hết hiệu lực
        when(resolver.catalog()).thenReturn(new DocApprovalStatusCatalog.Catalog(Set.of("HetHieuLuc"), Map.of(), 0L));
        when(resolver.replacedIdsOf(20L)).thenReturn(List.of(10L));
        DocHeader oldChiCuc = DocHeader.builder().docHeaderId(10L).docTypeCode("QDNH").docNo("QD-CC-1")
                .approvalStatus("DaDuyet").build();
        when(headers.findActiveById(10L)).thenReturn(Optional.of(oldChiCuc));
        when(workflow.getGridAttrs(10L)).thenReturn(Map.of());
        when(branchScope.branchGridIds(Map.of())).thenReturn(Set.of());
        when(resolver.keepsApproved(oldChiCuc)).thenReturn(true);

        guard.onApproved(DocHeader.builder().docHeaderId(20L).docTypeCode("QDNH").docNo("QD-CC-2").build());

        assertThat(oldChiCuc.getApprovalStatus()).isEqualTo("DaDuyet");
        verify(headers, never()).save(oldChiCuc);
    }

    // ---- Vòng 8 Q7 / vòng 9 Q3 (AP_DOMAIN IMPORT_BRANCH_RULE) ----

    private DocBranchKinds rulesOn(DocBranchKinds.Rule... rules) {
        DocBranchKinds kinds = mock(DocBranchKinds.class);
        for (DocBranchKinds.Rule rule : rules) {
            when(kinds.on(rule)).thenReturn(true);
        }
        org.springframework.test.util.ReflectionTestUtils.setField(guard, "branchKinds", kinds);
        return kinds;
    }

    private void cucVersions() {
        DocHeader cuc = DocHeader.builder().docHeaderId(3L).docNo("QD-CUC-1").status(1).build();
        when(headers.findByDirectionAndDocNoOrderByDocHeaderIdDesc("IMPORT", "QD-CUC-1")).thenReturn(List.of(cuc));
        when(resolver.predecessors(3L)).thenReturn(List.of(
                DocHeader.builder().docHeaderId(2L).docNo("QD-CUC-0").approvalStatus("DaDuyet").build()));
        when(resolver.successors(3L)).thenReturn(List.of(
                DocHeader.builder().docHeaderId(13L).docNo("QD-CUC-2").approvalStatus("DaDuyet").build()));
    }

    @Test
    void replacedBasisCannotBeChosenWhenTheRuleIsOn() {
        cucVersions();
        assertThatCode(() -> guard.validateSave("QDNH", "IMPORT", null, attrs(GNV, null))).doesNotThrowAnyException();

        rulesOn(DocBranchKinds.Rule.BASIS_NOT_REPLACED);
        Map<String, String> basisAttrs = attrs(GNV, null);
        assertThatThrownBy(() -> guard.validateSave("QDNH", "IMPORT", null, basisAttrs))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.replacement.basisReplaced:QD-CUC-1");
        // Sửa bản đã lưu mà không đổi căn cứ: không kiểm lại
        when(workflow.getAttrsByDocHeaderIds(List.of(5L))).thenReturn(Map.of(5L, Map.of("DECISION_NO", "QD-CUC-1")));
        assertThatCode(() -> guard.validateSave("QDNH", "IMPORT", 5L, attrs(GNV, null))).doesNotThrowAnyException();
    }

    @Test
    void pendingSuccessorDoesNotRetireTheBasis() {
        DocHeader cuc = DocHeader.builder().docHeaderId(3L).docNo("QD-CUC-1").status(1).build();
        when(headers.findByDirectionAndDocNoOrderByDocHeaderIdDesc("IMPORT", "QD-CUC-1")).thenReturn(List.of(cuc));
        when(resolver.successors(3L)).thenReturn(List.of(
                DocHeader.builder().docHeaderId(13L).docNo("QD-CUC-2").approvalStatus("DuThao").build()));
        rulesOn(DocBranchKinds.Rule.BASIS_NOT_REPLACED);

        assertThatCode(() -> guard.validateSave("QDNH", "IMPORT", null, attrs(GNV, null))).doesNotThrowAnyException();
    }

    @Test
    void sameKeyAcrossBasisVersionsWhenTheRuleIsOn() {
        cucVersions();
        rulesOn(DocBranchKinds.Rule.REPLACEMENT_ACROSS_BASIS_VERSIONS);

        guard.validateSave("QDNH", "IMPORT", null, attrs(GNV, null));

        verify(jdbc).queryForList(anyString(), argThat((Map<String, ?> p) -> p != null
                && List.of("QD-CUC-1", "QD-CUC-0", "QD-CUC-2").equals(p.get("bases"))));
    }

    // ---- Vòng 13 Q2: Công văn nhập hàng cấp Chi cục ≡ QĐ giao nhiệm vụ (AP_DOMAIN IMPORT_BRANCH_KIND_GROUP) ----

    private static final String CV = "Công văn nhập hàng";

    private void kindGroup(String... members) {
        List<String[]> rows = new java.util.ArrayList<>();
        rows.add(new String[]{"IMPORT_BRANCH_KIND_GROUP", "MO_NHANH_CHI_CUC", String.join(",", members)});
        org.springframework.test.util.ReflectionTestUtils.setField(guard, "branchKinds",
                DocBranchKindsRootLimitAndKindGroupTest.kindsOf(rows));
        // như AP_DOMAIN 2441 từ 02/11: Công văn nhập hàng có Số văn bản căn cứ
        exec.set("replacement.kinds", exec.text("replacement.kinds") + "," + CV);
    }

    @Test
    void officialLetterAndAssignmentDecisionOfTheSameBranchShareOneKey() {
        kindGroup(GNV, CV);
        when(jdbc.queryForList(anyString(), argThat((Map<String, ?> p) -> p != null
                && List.of(AppConstants.ApprovalStatus.APPROVED).equals(p.get("statuses"))
                && Set.of(GNV, CV).equals(p.get("kinds"))))).thenReturn(List.of(Map.of("DOC_NO", "CV-CC-1")));

        // Chi cục đã có Công văn Đã duyệt dưới QĐ Cục ⇒ lập QĐ giao NV cùng căn cứ phải là văn bản thay thế, và ngược lại
        Map<String, String> gnv = attrs(GNV, null);
        assertThatThrownBy(() -> guard.validateSave("QDNH", "IMPORT", null, gnv))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.replacement.required:CV-CC-1");
        Map<String, String> cv = attrs(CV, null);
        assertThatThrownBy(() -> guard.validateSave("QDNH", "IMPORT", null, cv))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.replacement.required:CV-CC-1");
        assertThatCode(() -> guard.validateSave("QDNH", "IMPORT", null, attrs(GNV, "CV-CC-1")))
                .doesNotThrowAnyException();
    }

    @Test
    void pendingOfficialLetterBlocksSubmittingTheAssignmentDecision() {
        kindGroup(GNV, CV);
        when(jdbc.queryForList(anyString(), argThat((Map<String, ?> p) -> p != null
                && List.of(AppConstants.ApprovalStatus.PENDING).equals(p.get("statuses"))
                && Set.of(GNV, CV).equals(p.get("kinds"))))).thenReturn(List.of(Map.of("DOC_NO", "CV-CC-2")));
        DocHeader doc = DocHeader.builder().docHeaderId(8L).docTypeCode("QDNH").direction("IMPORT").build();
        Map<String, String> gnv = attrs(GNV, null);

        assertThatThrownBy(() -> guard.validateSubmit(doc, gnv))
                .isInstanceOf(ValidationException.class).hasMessage("businessMinutes.replacement.pendingExists:CV-CC-2");
    }

    @Test
    void kindsOutsideTheGroupKeepTheirOwnKey() {
        kindGroup(GNV, CV);

        guard.validateSave("QDNH", "IMPORT", null, attrs("Quyết định nhập kho", null));

        verify(jdbc).queryForList(anyString(), argThat((Map<String, ?> p) -> p != null
                && Set.of("Quyết định nhập kho").equals(p.get("kinds"))));
    }

    @Test
    void approvalOfOtherDocTypesDoesNothing() {
        guard.onApproved(DocHeader.builder().docHeaderId(20L).docTypeCode("PNK").build());
        verify(resolver, never()).replacedIdsOf(any());
    }
}
