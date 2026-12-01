package com.fis.report.service;

import com.fis.core.helper.MessageHelper;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.entity.ReportInstance;
import com.fis.report.entity.ReportParameter;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportParameterRepository;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * Báo cáo khai {@code reportView.delete = false} (CLBQG: BA không có Xóa) — backend cũng chặn Xóa bản Dự thảo, không chỉ
 * ẩn nút ở FE. Báo cáo không khai cờ vẫn xóa như cũ.
 */
class ReportInstanceDeleteFlagTest {

    private final ReportConfigRepository configs = mock(ReportConfigRepository.class);
    private final ReportParameterRepository parameters = mock(ReportParameterRepository.class);
    private final ReportInstanceLifecycleService lifecycle = mock(ReportInstanceLifecycleService.class);
    private final ReportInstanceRepository repo = mock(ReportInstanceRepository.class);
    private final MessageHelper messages = mock(MessageHelper.class, inv -> inv.getArgument(0));
    private ReportInstanceServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReportInstanceServiceImpl(configs, parameters, null, null, null, lifecycle, null, null,
                messages, null, null, null);
        ReflectionTestUtils.setField(service, "repo", repo);
        when(repo.findById(9L)).thenReturn(Optional.of(ReportInstance.builder().reportInstanceId(9L)
                .reportConfigId(57L).approvalStatus(ApprovalStatus.DRAFT).createdBy("ktv.pt").build()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void báo_cáo_khai_delete_false_thì_không_xóa_được_bản_dự_thảo() {
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(rules("{\"delete\":false}")));

        assertThatThrownBy(() -> service.delete(9L))
                .isInstanceOf(ValidationException.class).hasMessage("reportInstance.delete.notAllowed");
        verify(repo, never()).deleteById(anyLong());
        verify(lifecycle, never()).clearSnapshot(anyLong());
    }

    @Test
    void báo_cáo_không_khai_cờ_xóa_vẫn_xóa_bản_dự_thảo() {
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(rules("{}")));

        service.delete(9L);

        verify(lifecycle).clearSnapshot(9L);
        verify(repo).deleteById(9L);
    }

    @Test
    void bật_deleteOwnerOnly_người_khác_người_lập_thì_không_xóa_được() {
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(rules("{\"deleteOwnerOnly\":true}")));
        login("ktv.khac");

        assertThatThrownBy(() -> service.delete(9L))
                .isInstanceOf(ValidationException.class).hasMessage("qualityReport.scope.denied");
        verify(repo, never()).deleteById(anyLong());
        verify(lifecycle, never()).clearSnapshot(anyLong());
    }

    @Test
    void bật_deleteOwnerOnly_người_lập_thì_xóa_được() {
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(rules("{\"deleteOwnerOnly\":true}")));
        login("ktv.pt");

        service.delete(9L);

        verify(repo).deleteById(9L);
    }

    @Test
    void không_bật_deleteOwnerOnly_người_khác_vẫn_xóa_được() {
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(rules("{}")));
        login("ktv.khac");

        service.delete(9L);

        verify(repo).deleteById(9L);
    }

    /** Đăng nhập với tên người dùng cho trước. */
    private static void login(String username) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").claim("preferred_username", username).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    /** Tham số mang {@code reportView} cho trước. */
    private static ReportParameter rules(String reportView) {
        ReportParameter p = new ReportParameter();
        p.setHiddenName("p_OrgUnitId");
        p.setScriptOnChange("{\"reportParamRules\":1,\"reportView\":" + reportView + "}");
        return p;
    }
}
