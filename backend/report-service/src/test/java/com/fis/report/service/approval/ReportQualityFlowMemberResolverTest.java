package com.fis.report.service.approval;

import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.resolve.SignerPlanService;
import com.fis.approval.resolve.SignerPlanService.SignerPlan;
import com.fis.approval.resolve.SignerPlanService.StepPlan;
import com.fis.report.dto.ReportQualityUnitDto;
import com.fis.report.entity.ReportConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportQualityFlowMemberResolverTest {

    private static final ReportQualityUnitDto DEPT =
            new ReportQualityUnitDto(120L, "CDTNN", "Cục", "DEPT", null, "Hà Nội");

    private final SignerPlanService signerPlanService = mock(SignerPlanService.class);
    private final ReportConfig config = ReportConfig.builder().reportConfigId(39L).code("CLGNK")
            .flowableProcessKey("bc-cl-{orgLevel}").build();
    private final ReportQualityFlowMemberResolver resolver = new ReportQualityFlowMemberResolver(signerPlanService);

    @Test
    void người_ký_bước_duyệt_của_đơn_vị_là_thành_viên_luồng_theo_quy_trình_của_cấp_đơn_vị() {
        when(signerPlanService.plan(any(), anyMap())).thenReturn(plan(
                step(false, "lap", List.of("lap")),
                step(true, null, List.of("khcn1", "khcn2")),
                step(true, "ct", List.of("ct"))));

        assertThat(resolver.isApprover(config, DEPT, "khcn2")).isTrue();
        assertThat(resolver.isApprover(config, DEPT, "ct")).isTrue();

        ArgumentCaptor<ApprovalTarget> target = ArgumentCaptor.forClass(ApprovalTarget.class);
        verify(signerPlanService, org.mockito.Mockito.atLeastOnce()).plan(target.capture(), anyMap());
        assertThat(target.getValue().getProcessKey()).isEqualTo("bc-cl-dept");
        assertThat(target.getValue().getOrgId()).isEqualTo(120L);
    }

    @Test
    void người_lập_người_ngoài_luồng_hoặc_người_được_chọn_ký_thay_đúng_bước_được_xét_đúng() {
        when(signerPlanService.plan(any(), anyMap())).thenReturn(plan(
                step(false, "lap", List.of("lap")),
                new StepPlan("HEAD", "HEAD", "HEAD", null, true, "ct", "ct", List.of("ct"), "thay", "thay", null)));

        assertThat(resolver.isApprover(config, DEPT, "lap")).isFalse();
        assertThat(resolver.isApprover(config, DEPT, "khac")).isFalse();
        assertThat(resolver.isApprover(config, DEPT, "thay")).isTrue();
    }

    @Test
    void không_tra_được_quy_trình_hoặc_thiếu_thông_tin_thì_không_cho_phép() {
        when(signerPlanService.plan(any(), anyMap())).thenThrow(new IllegalStateException("bpm down"));
        assertThat(resolver.isApprover(config, DEPT, "ct")).isFalse();

        ReportConfig noFlow = ReportConfig.builder().reportConfigId(40L).code("X").build();
        assertThat(resolver.isApprover(noFlow, DEPT, "ct")).isFalse();
        assertThat(resolver.isApprover(config, DEPT, null)).isFalse();
        assertThat(resolver.isApprover(config, null, "ct")).isFalse();
    }

    @Test
    void báo_cáo_engine_tra_luồng_theo_cây_kho_không_bật_chế_độ_sơ_đồ_tổ_chức() {
        java.util.List<Boolean> organizationScope = new java.util.ArrayList<>();
        when(signerPlanService.plan(any(), anyMap())).thenAnswer(inv -> {
            organizationScope.add(ReportOrganizationScopeContext.isActive());
            return plan(step(false, "lap", List.of("lap")), step(true, "ct", List.of("ct")));
        });

        assertThat(resolver.isWarehouseApprover(config, 7L, "BRANCH", "ct")).isTrue();
        assertThat(resolver.isWarehouseApprover(config, 7L, "BRANCH", "lap")).isFalse();
        assertThat(resolver.isWarehouseApprover(config, null, "BRANCH", "ct")).isFalse();
        assertThat(resolver.isWarehouseApprover(config, 7L, null, "ct")).isFalse();

        ArgumentCaptor<ApprovalTarget> target = ArgumentCaptor.forClass(ApprovalTarget.class);
        verify(signerPlanService, times(2)).plan(target.capture(), anyMap());
        assertThat(target.getValue().getProcessKey()).isEqualTo("bc-cl-branch");
        assertThat(target.getValue().getOrgId()).isEqualTo(7L);
        assertThat(organizationScope).containsOnly(false);
    }

    @Test
    void thiếu_quy_trình_thì_không_gọi_tra_cứu() {
        resolver.isApprover(ReportConfig.builder().code("X").build(), DEPT, "ct");
        verify(signerPlanService, never()).plan(any(), anyMap());
    }

    /** Kế hoạch ký gồm các bước cho sẵn. */
    private static SignerPlan plan(StepPlan... steps) {
        return new SignerPlan(List.of(steps), List.of());
    }

    /** Một bước ký; {@code editable = false} là bước Người lập. */
    private static StepPlan step(boolean editable, String defaultUser, List<String> candidates) {
        return new StepPlan("S", "S", "S", null, editable, defaultUser, defaultUser, candidates, null, null, null);
    }
}
