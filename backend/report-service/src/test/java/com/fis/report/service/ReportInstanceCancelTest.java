package com.fis.report.service;

import com.fis.core.helper.MessageHelper;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.dto.ReportInstanceDto;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.entity.ReportParameter;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.approval.ReportApprovalService;
import com.fis.report.service.approval.ReportQualityFlowMemberResolver;
import com.fis.report.service.impl.ReportInstanceLifecycleService;
import com.fis.report.service.impl.ReportInstanceServiceImpl;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Hủy bản Đã duyệt trên engine (spec 002 FR-075, FR-083): chỉ báo cáo bật {@code reportView.cancel}, chỉ người có vai ký
 * ở đơn vị cha trực tiếp của đơn vị lập (cây kho), lý do bắt buộc ≤ 500 ký tự; trạng thái khác Đã duyệt là E-08.
 */
class ReportInstanceCancelTest {

    private static final long CHI_CUC = 20L;
    private static final long CUC = 1L;

    private final ReportConfigRepository configs = mock(ReportConfigRepository.class);
    private final ReportParameterRepository parameters = mock(ReportParameterRepository.class);
    private final ReportApprovalService approval = mock(ReportApprovalService.class);
    private final ReportInstanceLifecycleService lifecycle = mock(ReportInstanceLifecycleService.class);
    private final ReportQualityFlowMemberResolver flowMembers = mock(ReportQualityFlowMemberResolver.class);
    private final ReportInstanceRepository repo = mock(ReportInstanceRepository.class);
    private final MessageHelper messages = mock(MessageHelper.class, inv -> inv.getArgument(0));
    private final ReportConfig config = ReportConfig.builder().reportConfigId(57L).code("CLBQG")
            .name("Báo cáo chất lượng công tác bảo quản gạo").flowableProcessKey("bc-cl-{orgLevel}").build();
    private ReportInstanceServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReportInstanceServiceImpl(configs, parameters, null, approval, null, lifecycle, null, null,
                messages, flowMembers, null, null);
        ReflectionTestUtils.setField(service, "repo", repo);
        when(configs.findById(57L)).thenReturn(Optional.of(config));
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(cancelEnabled(true)));
        when(repo.findWarehouseParentId(CHI_CUC)).thenReturn(CUC);
        when(repo.findWarehouseLevel(CUC)).thenReturn("DEPT");
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(lifecycle.readParams(any())).thenReturn(Map.of());
        when(flowMembers.isWarehouseApprover(config, CUC, "DEPT", "cuc.ct")).thenReturn(true);
        login("cuc.ct", CUC);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void cấp_trên_trực_tiếp_có_vai_ký_hủy_bản_đã_duyệt_và_ghi_lý_do_người_thời_điểm() {
        ReportInstance instance = approved();
        when(repo.findByIdForUpdate(9L)).thenReturn(Optional.of(instance));

        ReportInstanceDto dto = service.cancel(9L, "  Số liệu sai  ");

        assertThat(dto.getApprovalStatus()).isEqualTo(ApprovalStatus.CANCELLED);
        assertThat(dto.getCancelReason()).isEqualTo("Số liệu sai");
        assertThat(instance.getCancelReason()).isEqualTo("Số liệu sai");
        assertThat(instance.getCancelledBy()).isEqualTo("cuc.ct");
        assertThat(instance.getCancelledAt()).isNotNull();
        assertThat(instance.getCurrentFileKey()).isEqualTo("signed.pdf");
        verify(repo).save(instance);
    }

    @Test
    void bản_không_còn_ở_trạng_thái_đã_duyệt_thì_báo_đã_đổi_trạng_thái() {
        ReportInstance instance = approved();
        instance.setApprovalStatus(ApprovalStatus.PENDING);
        when(repo.findByIdForUpdate(9L)).thenReturn(Optional.of(instance));

        assertThatThrownBy(() -> service.cancel(9L, "Lý do"))
                .isInstanceOf(ValidationException.class).hasMessage("qualityReport.status.changed");
        verify(repo, never()).save(any());
    }

    @Test
    void không_phải_cấp_trên_trực_tiếp_không_có_vai_ký_hoặc_báo_cáo_chưa_bật_hủy_thì_không_có_quyền() {
        when(repo.findByIdForUpdate(9L)).thenAnswer(inv -> Optional.of(approved()));

        login("cuc.ct", 99L);
        assertThatThrownBy(() -> service.cancel(9L, "Lý do")).hasMessage("qualityReport.scope.denied");

        login("cuc.nv", CUC);
        assertThatThrownBy(() -> service.cancel(9L, "Lý do")).hasMessage("qualityReport.scope.denied");

        login("cuc.ct", CUC);
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(cancelEnabled(false)));
        assertThatThrownBy(() -> service.cancel(9L, "Lý do")).hasMessage("qualityReport.scope.denied");
        verify(repo, never()).save(any());
    }

    @Test
    void lý_do_trống_hoặc_quá_500_ký_tự_bị_từ_chối() {
        when(repo.findByIdForUpdate(9L)).thenAnswer(inv -> Optional.of(approved()));

        assertThatThrownBy(() -> service.cancel(9L, "   ")).hasMessage("qualityReport.cancel.reasonRequired");
        assertThatThrownBy(() -> service.cancel(9L, null)).hasMessage("qualityReport.cancel.reasonRequired");
        assertThatThrownBy(() -> service.cancel(9L, "x".repeat(501))).hasMessage("qualityReport.reason.tooLong");
        assertThatCode(() -> service.cancel(9L, "x".repeat(500))).doesNotThrowAnyException();
    }

    @Test
    void chi_tiết_trả_cờ_hủy_theo_quyền_và_lý_do_hủy() {
        ReportInstance instance = approved();
        when(repo.findById(9L)).thenReturn(Optional.of(instance));
        when(approval.signatures(9L)).thenReturn(List.of());

        assertThat(service.getDetail(9L).getCanCancel()).isTrue();

        login("cuc.nv", CUC);
        assertThat(service.getDetail(9L).getCanCancel()).isFalse();

        instance.setApprovalStatus(ApprovalStatus.CANCELLED);
        instance.setCancelReason("Số liệu sai");
        ReportInstanceDto cancelled = service.getDetail(9L);
        assertThat(cancelled.getCanCancel()).isFalse();
        assertThat(cancelled.getCancelReason()).isEqualTo("Số liệu sai");
    }

    /** Báo cáo không bật Hủy (CLGXK, CLBQM…): kiểm cờ trước, không tra đơn vị cha hay luồng duyệt. */
    @Test
    void chi_tiết_báo_cáo_không_bật_hủy_không_tra_đơn_vị_cha() {
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(cancelEnabled(false)));
        when(repo.findById(9L)).thenReturn(Optional.of(approved()));
        when(approval.signatures(9L)).thenReturn(List.of());

        assertThat(service.getDetail(9L).getCanCancel()).isFalse();
        verify(repo, never()).findWarehouseParentId(any());
        verify(flowMembers, never()).isWarehouseApprover(any(), any(), any(), any());
    }

    /** Danh sách của báo cáo không bật Hủy: chỉ đọc tham số một lần như trước, không tra đơn vị cha. */
    @Test
    void danh_sách_báo_cáo_không_bật_hủy_không_tra_đơn_vị_cha() {
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(cancelEnabled(false)));
        com.fis.report.service.impl.ReportInstanceSearchScope scope =
                mock(com.fis.report.service.impl.ReportInstanceSearchScope.class);
        ReflectionTestUtils.setField(service, "searchScope", scope);
        when(repo.findAll(org.mockito.ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<ReportInstance>>any(),
                any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(approved())));
        var filter = new com.fis.report.model.request.ReportInstanceFilterRequest();
        filter.setReportConfigId(57L);
        var request = new com.fis.common.model.request.SearchRequest<com.fis.report.model.request.ReportInstanceFilterRequest>();
        request.setFilter(filter);

        var page = service.search(request);

        assertThat(page.getContent()).isNotEmpty()
                .allMatch(row -> Boolean.FALSE.equals(row.getCanCancel()));
        verify(parameters, times(1)).findByReportConfigIdAndStatus(57L, 1);
        verify(repo, never()).findWarehouseParentId(any());
    }

    /** Bản Đã duyệt của Chi cục, file đã ký. */
    private static ReportInstance approved() {
        return ReportInstance.builder().reportInstanceId(9L).reportConfigId(57L).orgId(CHI_CUC)
                .orgName("Chi cục DTNN khu vực I").approvalStatus(ApprovalStatus.APPROVED)
                .currentFileKey("signed.pdf").build();
    }

    /** Tham số mang cờ {@code reportView.cancel}. */
    private static ReportParameter cancelEnabled(boolean enabled) {
        ReportParameter p = new ReportParameter();
        p.setHiddenName("p_OrgUnitId");
        p.setScriptOnChange("{\"reportParamRules\":1,\"reportView\":{\"cancel\":" + enabled + "}}");
        return p;
    }

    /** Đăng nhập với tên người dùng và đơn vị kho (claim {@code warehouseId}). */
    private static void login(String username, long warehouseId) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none")
                .claim("preferred_username", username).claim("warehouseId", warehouseId).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
