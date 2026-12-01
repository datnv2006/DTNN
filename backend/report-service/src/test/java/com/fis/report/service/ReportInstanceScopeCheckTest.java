package com.fis.report.service;

import com.fis.core.helper.MessageHelper;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.entity.ReportParameter;
import com.fis.report.model.request.ReportInstanceFilterRequest;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.approval.ReportApprovalService;
import com.fis.report.service.impl.ReportInstanceLifecycleService;
import com.fis.report.service.impl.ReportInstanceServiceImpl;
import com.fis.common.model.request.SearchRequest;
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
 * Quyền gửi duyệt và phạm vi dữ liệu (spec 002 FR-073, FR-090, E-06; plan R8, R9) — chỉ báo cáo bật
 * {@code reportView.scopeCheck}: chỉ người lập được Gửi duyệt; bản / đơn vị ngoài cây con của đơn vị người gọi
 * (claim {@code warehouseId}) thì bị chặn. Báo cáo không bật cờ giữ nguyên như cũ.
 */
class ReportInstanceScopeCheckTest {

    private static final long CHI_CUC = 6L;
    private static final long DIEM_KHO = 9L;
    private static final long CHI_CUC_KHAC = 30L;

    private final ReportConfigRepository configs = mock(ReportConfigRepository.class);
    private final ReportParameterRepository parameters = mock(ReportParameterRepository.class);
    private final ReportApprovalService approval = mock(ReportApprovalService.class);
    private final ReportInstanceLifecycleService lifecycle = mock(ReportInstanceLifecycleService.class);
    private final ReportInstanceRepository repo = mock(ReportInstanceRepository.class);
    private final MessageHelper messages = mock(MessageHelper.class, inv -> inv.getArgument(0));
    private ReportInstanceServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReportInstanceServiceImpl(configs, parameters, null, approval, null, lifecycle, null, null,
                messages, null, null, null);
        ReflectionTestUtils.setField(service, "repo", repo);
        when(configs.findById(57L)).thenReturn(Optional.of(ReportConfig.builder().reportConfigId(57L).code("CLBQG").build()));
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(scopeCheck(true)));
        when(lifecycle.readParams(any())).thenReturn(Map.of());
        when(approval.signatures(any())).thenReturn(List.of());
        when(approval.submit(any(), any())).thenAnswer(inv -> draft(DIEM_KHO));
        when(approval.approve(any())).thenAnswer(inv -> draft(DIEM_KHO));
        when(repo.countWarehouseInSubtree(CHI_CUC, DIEM_KHO)).thenReturn(1L);
        when(repo.countWarehouseInSubtree(CHI_CUC, CHI_CUC_KHAC)).thenReturn(0L);
        when(repo.countWarehouseInSubtree(DIEM_KHO, CHI_CUC)).thenReturn(0L);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void chỉ_người_lập_được_gửi_duyệt() {
        when(repo.findById(1L)).thenReturn(Optional.of(draft(DIEM_KHO)));

        login("nguoi.khac", DIEM_KHO);
        assertThatThrownBy(() -> service.submit(1L)).hasMessage("qualityReport.scope.denied");
        verify(approval, never()).submit(any(), any());

        login("ktv.pl", DIEM_KHO);
        assertThatCode(() -> service.submit(1L)).doesNotThrowAnyException();
        verify(approval).submit(eq(1L), any());
    }

    @Test
    void báo_cáo_không_bật_cờ_thì_ai_cũng_gửi_duyệt_được_như_cũ() {
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(scopeCheck(false)));
        when(repo.findById(1L)).thenReturn(Optional.of(draft(DIEM_KHO)));
        login("nguoi.khac", CHI_CUC_KHAC);

        assertThatCode(() -> service.submit(1L)).doesNotThrowAnyException();
        verify(repo, never()).countWarehouseInSubtree(any(), any());
    }

    @Test
    void xem_chi_tiết_và_phê_duyệt_bản_ngoài_cây_con_bị_chặn() {
        when(repo.findById(1L)).thenReturn(Optional.of(draft(CHI_CUC_KHAC)));
        login("cc.ld", CHI_CUC);

        assertThatThrownBy(() -> service.getDetail(1L)).hasMessage("qualityReport.scope.denied");
        assertThatThrownBy(() -> service.approve(1L, null)).hasMessage("qualityReport.scope.denied");
        verify(approval, never()).approve(any());
    }

    @Test
    void cấp_trên_xem_được_bản_của_đơn_vị_con_cấp_dưới_không_xem_được_bản_cấp_trên() {
        when(repo.findById(1L)).thenReturn(Optional.of(draft(DIEM_KHO)));
        when(repo.findById(2L)).thenReturn(Optional.of(draft(CHI_CUC)));

        login("cc.ld", CHI_CUC);
        assertThatCode(() -> service.getDetail(1L)).doesNotThrowAnyException();

        login("ktv.pl", DIEM_KHO);
        assertThatCode(() -> service.getDetail(1L)).doesNotThrowAnyException();
        assertThatThrownBy(() -> service.getDetail(2L)).hasMessage("qualityReport.scope.denied");
    }

    @Test
    void tìm_kiếm_đơn_vị_ngoài_cây_con_bị_chặn() {
        login("ktv.pl", DIEM_KHO);
        var filter = new ReportInstanceFilterRequest();
        filter.setReportConfigId(57L);
        filter.setOrgId(CHI_CUC);
        var request = new SearchRequest<ReportInstanceFilterRequest>();
        request.setFilter(filter);

        assertThatThrownBy(() -> service.search(request)).hasMessage("qualityReport.scope.denied");
    }

    @Test
    void lập_báo_cáo_cho_đơn_vị_ngoài_cây_con_bị_chặn_và_không_lưu() {
        login("ktv.pl", DIEM_KHO);

        assertThatThrownBy(() -> service.create(57L, CHI_CUC, "Chi cục KV I", Map.of()))
                .hasMessage("qualityReport.scope.denied");
        verify(repo, never()).save(any());
    }

    @Test
    void báo_cáo_không_bật_cờ_thì_lập_không_kiểm_phạm_vi_như_cũ() {
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(scopeCheck(false)));
        login("ktv.pl", DIEM_KHO);

        // Các bước sau kiểm phạm vi (kiểm trùng, lưu) không dựng trong test này — chỉ cần chắc không tra cây kho.
        catchThrowable(() -> service.create(57L, CHI_CUC, "Chi cục KV I", Map.of()));
        verify(repo, never()).countWarehouseInSubtree(any(), any());
    }

    /** Bản Dự thảo do ktv.pl lập tại đơn vị {@code orgId}. */
    private static ReportInstance draft(long orgId) {
        return ReportInstance.builder().reportInstanceId(1L).reportConfigId(57L).orgId(orgId)
                .approvalStatus(ApprovalStatus.DRAFT).createdBy("ktv.pl").build();
    }

    /** Tham số mang cờ {@code reportView.scopeCheck}. */
    private static ReportParameter scopeCheck(boolean enabled) {
        ReportParameter p = new ReportParameter();
        p.setHiddenName("p_OrgUnitId");
        p.setScriptOnChange("{\"reportParamRules\":1,\"reportView\":{\"scopeCheck\":" + enabled + "}}");
        return p;
    }

    /** Đăng nhập với tên người dùng và đơn vị kho (claim {@code warehouseId}). */
    private static void login(String username, long warehouseId) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none")
                .claim("preferred_username", username).claim("warehouseId", warehouseId).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
