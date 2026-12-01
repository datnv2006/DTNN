package com.fis.report.service.approval;

import com.business.common.entity.SyncUser;
import com.business.common.repository.SyncUserRepository;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.resolve.SignerPlanService;
import com.fis.approval.resolve.SignerPlanService.SignerPlan;
import com.fis.approval.resolve.SignerPlanService.StepPlan;
import com.fis.report.dto.ReportQualityUnitDto;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportQualitySignerNameResolverTest {

    private static final ReportQualityUnitDto BRANCH =
            new ReportQualityUnitDto(121L, "CCKVI", "Chi cục", "BRANCH", 120L, "Hà Nội");
    private static final ReportQualityUnitDto BUILDING =
            new ReportQualityUnitDto(123L, "CCKVI-K1", "Kho 1", "BUILDING", 122L, "Hà Nội");

    private final SignerPlanService signerPlanService = mock(SignerPlanService.class);
    private final SyncUserRepository userRepository = mock(SyncUserRepository.class);
    private final ReportConfig config = ReportConfig.builder().reportConfigId(39L).code("CLGNK")
            .flowableProcessKey("bc-cl-{orgLevel}").build();
    private ReportQualitySignerNameResolver resolver;

    @BeforeEach
    void setUp() {
        when(userRepository.findByUsername("ktbq")).thenReturn(Optional.of(user("ktbq", "Trần Thị Kiểm")));
        when(userRepository.findByUsername("cct")).thenReturn(Optional.of(user("cct", "Lê Văn Trưởng")));
        when(userRepository.findByUsername("thay")).thenReturn(Optional.of(user("thay", "Phạm Văn Thay")));
        resolver = new ReportQualitySignerNameResolver(signerPlanService, userRepository);
    }

    @Test
    void bước_cuối_vào_khối_thủ_trưởng_bước_trước_vào_khối_kiểm_tra_bỏ_bước_người_lập() {
        when(signerPlanService.plan(any(), anyMap())).thenReturn(plan(
                step("CREATOR", false, "lap", null), step("KTBQ", true, "ktbq", null), step("HEAD", true, "cct", null)));

        Map<String, Object> names = resolver.resolve(config, BRANCH, null);

        assertThat(names).containsEntry("P_TEN_NGUOI_KIEM_TRA", "Trần Thị Kiểm")
                .containsEntry("P_TEN_THU_TRUONG", "Lê Văn Trưởng");
    }

    @Test
    void người_được_chọn_ký_thay_được_ưu_tiên_hơn_người_mặc_định() {
        when(signerPlanService.plan(any(), anyMap())).thenReturn(plan(
                step("CREATOR", false, "lap", null), step("HEAD", true, "cct", "thay")));

        Map<String, Object> names = resolver.resolve(config, BRANCH, ReportInstance.builder().reportInstanceId(9L).build());

        assertThat(names).containsEntry("P_TEN_THU_TRUONG", "Phạm Văn Thay").containsEntry("P_TEN_NGUOI_KIEM_TRA", "");
    }

    @Test
    void kho_dùng_quy_trình_điểm_kho_và_đơn_vị_của_hồ_sơ() {
        when(signerPlanService.plan(any(), anyMap())).thenReturn(plan(step("HEAD", true, "cct", null)));

        resolver.resolve(config, BUILDING, ReportInstance.builder().reportInstanceId(9L).build());

        ArgumentCaptor<ApprovalTarget> target = ArgumentCaptor.forClass(ApprovalTarget.class);
        verify(signerPlanService).plan(target.capture(), anyMap());
        assertThat(target.getValue().getProcessKey()).isEqualTo("bc-cl-site");
        assertThat(target.getValue().getOrgId()).isEqualTo(123L);
        assertThat(target.getValue().businessKey()).isEqualTo("REPORT_INSTANCE:9");
    }

    @Test
    void chưa_xác_định_được_người_ký_hoặc_không_tra_được_quy_trình_thì_để_trống() {
        when(signerPlanService.plan(any(), anyMap())).thenReturn(plan(step("HEAD", true, null, null)));
        assertThat(resolver.resolve(config, BRANCH, null)).containsEntry("P_TEN_THU_TRUONG", "");

        when(signerPlanService.plan(any(), anyMap())).thenThrow(new IllegalStateException("bpm down"));
        assertThat(resolver.resolve(config, BRANCH, null))
                .containsEntry("P_TEN_THU_TRUONG", "").containsEntry("P_TEN_NGUOI_KIEM_TRA", "");
    }

    @Test
    void báo_cáo_chưa_cấu_hình_quy_trình_thì_để_trống_mà_không_gọi_tra_cứu() {
        ReportConfig noFlow = ReportConfig.builder().reportConfigId(40L).code("X").build();

        assertThat(resolver.resolve(noFlow, BRANCH, null)).containsEntry("P_TEN_THU_TRUONG", "");
    }

    @Test
    void báo_cáo_engine_tra_người_ký_theo_cây_kho_của_điểm_kho() {
        boolean[] organizationScope = {true};
        when(signerPlanService.plan(any(), anyMap())).thenAnswer(inv -> {
            organizationScope[0] = ReportOrganizationScopeContext.isActive();
            return plan(step("CREATOR", false, "lap", null), step("SITE_HEAD", true, "cct", null));
        });
        ReportConfig engine = ReportConfig.builder().reportConfigId(57L).code("CLBQG")
                .flowableProcessKey("bc-clbqg-{orgLevel}").build();

        var names = resolver.resolveWarehouse(engine, 9L, "SITE", 70L);

        assertThat(names.head()).isEqualTo("Lê Văn Trưởng");
        assertThat(names.checker()).isEmpty();
        assertThat(organizationScope[0]).isFalse();
        ArgumentCaptor<ApprovalTarget> target = ArgumentCaptor.forClass(ApprovalTarget.class);
        verify(signerPlanService).plan(target.capture(), anyMap());
        assertThat(target.getValue().getProcessKey()).isEqualTo("bc-clbqg-site");
        assertThat(target.getValue().getOrgId()).isEqualTo(9L);
        assertThat(target.getValue().businessKey()).isEqualTo("REPORT_INSTANCE:70");
    }

    @Test
    void báo_cáo_engine_chưa_có_đơn_vị_thì_để_trống_mà_không_gọi_tra_cứu() {
        var names = resolver.resolveWarehouse(config, null, null, null);

        assertThat(names.head()).isEmpty();
        assertThat(names.checker()).isEmpty();
    }

    /** Hồ sơ người dùng có họ tên. */
    private static SyncUser user(String username, String fullName) {
        SyncUser user = new SyncUser();
        user.setUsername(username);
        user.setFullName(fullName);
        return user;
    }

    /** Kế hoạch ký gồm các bước cho sẵn. */
    private static SignerPlan plan(StepPlan... steps) {
        return new SignerPlan(List.of(steps), List.of());
    }

    /** Một bước ký; {@code editable = false} là bước Người lập. */
    private static StepPlan step(String role, boolean editable, String defaultUser, String chosenUser) {
        return new StepPlan(role, role, role, null, editable, defaultUser, defaultUser,
                defaultUser == null ? List.of() : List.of(defaultUser), chosenUser, chosenUser, null);
    }
}
