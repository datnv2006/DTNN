package com.fis.configengine.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Vòng 13 (02/11/2026) — Công văn nhập hàng: Q1 chỉ dựng cây ở Nhập theo kế hoạch · Mua trực tiếp
 * ({@code IMPORT_BRANCH_ROOT_LIMITED_KIND}); Q2 Công văn cấp Chi cục và QĐ giao nhiệm vụ cùng một nhánh
 * ({@code IMPORT_BRANCH_KIND_GROUP}). Cả hai đọc từ AP_DOMAIN, không viết cứng tên loại hay mã quy trình.
 */
class DocBranchKindsRootLimitAndKindGroupTest {

    static final String CV = "Công văn nhập hàng";
    static final String GNV = "Quyết định giao nhiệm vụ nhập hàng cho các điểm kho";
    private static final String CHI_TIEU = "Quyết định giao chỉ tiêu kế hoạch nhập hàng";

    private final List<String[]> rows = new ArrayList<>();
    private DocBranchKinds kinds;

    @BeforeEach
    void setUp() {
        kinds = kindsOf(rows);
    }

    /** {@link DocBranchKinds} thật trên các dòng AP_DOMAIN {@code rows} (TYPE, CODE, VALUE). */
    @SuppressWarnings("unchecked")
    static DocBranchKinds kindsOf(List<String[]> rows) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(i -> rows);
        return new DocBranchKinds(jdbc, TestExecConfig.seeded());
    }

    private void row(String type, String code, String value) {
        rows.add(new String[]{type, code, value});
    }

    private static Map<String, String> kind(String k) {
        return Map.of("DECISION_KIND", k);
    }

    @Test
    void limitedKindBuildsTheTreeOnlyInTheProcessesThatListIt() {
        row("IMPORT_BRANCH_ROOT_LIMITED_KIND", "NHAP_LTM_DTHAU", CV);
        row("IMPORT_BRANCH_ROOT_LIMITED_KIND", "NHAP_LTM_TTIEP", " " + CV + " ");

        assertThat(kinds.rootBlocked("NHAP_LTM_DTHAU", kind(CV))).isFalse();
        assertThat(kinds.rootBlocked("NHAP_LTM_TTIEP", kind(CV + " "))).isFalse();
        assertThat(kinds.rootBlocked("NHAP_LTM_KHAC", kind(CV))).isTrue();
        assertThat(kinds.rootBlocked("NHAP_VT_DCNB", kind(CV))).isTrue();
        assertThat(kinds.rootBlocked(null, kind(CV))).isTrue();
    }

    @Test
    void kindsNotDeclaredAsLimitedKeepBuildingTheTreeEverywhere() {
        row("IMPORT_BRANCH_ROOT_LIMITED_KIND", "NHAP_LTM_DTHAU", CV);

        assertThat(kinds.rootBlocked("NHAP_LTM_KHAC", kind(CHI_TIEU))).isFalse();
        assertThat(kinds.rootBlocked("NHAP_LTM_KHAC", Map.of())).isFalse();
        assertThat(kinds.rootBlocked("NHAP_LTM_KHAC", null)).isFalse();
    }

    @Test
    void withoutAnyRowNothingIsBlocked() {
        assertThat(kinds.rootBlocked("NHAP_LTM_KHAC", kind(CV))).isFalse();
        assertThat(kinds.equivalentKinds(CV)).containsExactly(CV);
    }

    @Test
    void singleMemberGroupAndBlankKindAreIgnored() {
        row("IMPORT_BRANCH_KIND_GROUP", "LE", CV);
        assertThat(kinds.equivalentKinds(CV)).containsExactly(CV);
        assertThat(kinds.equivalentKinds(" ")).isEmpty();
        assertThat(kinds.equivalentKinds(null)).isEmpty();
    }

    @Test
    void kindsOfTheSameGroupAreEquivalentBothWays() {
        row("IMPORT_BRANCH_KIND_GROUP", "MO_NHANH_CHI_CUC", GNV + ", " + CV);

        assertThat(kinds.equivalentKinds(CV)).containsExactlyInAnyOrder(CV, GNV);
        assertThat(kinds.equivalentKinds(" " + GNV)).containsExactlyInAnyOrder(CV, GNV);
        assertThat(kinds.equivalentKinds("Quyết định nhập kho")).containsExactly("Quyết định nhập kho");
    }

    @Test
    void groupRowsDoNotLeakIntoOpeningKinds() {
        row("IMPORT_BRANCH_KIND_GROUP", "MO_NHANH_CHI_CUC", GNV + "," + CV);
        row("IMPORT_BRANCH_OPENING_KIND", "NHAP_LTM_DTHAU", GNV + "," + CV);

        assertThat(kinds.opening("NHAP_LTM_DTHAU")).containsExactlyInAnyOrder(GNV, CV);
        assertThat(kinds.opening("MO_NHANH_CHI_CUC")).isEmpty();
    }
}
