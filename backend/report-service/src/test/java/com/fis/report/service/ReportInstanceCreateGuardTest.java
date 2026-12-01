package com.fis.report.service;

import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportParameter;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.impl.ReportInstanceDuplicateGuard;
import com.fis.report.service.impl.ReportInstanceServiceImpl;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Lập báo cáo (spec 002): khóa định nghĩa báo cáo TRƯỚC khi kiểm trùng để hai lần Lưu đồng thời chỉ ra một bản (E-07,
 * NFR-009); câu chặn cấp Kho lấy theo {@code reportView.minimumCreateMessage} khi báo cáo khai (E-15).
 */
class ReportInstanceCreateGuardTest {

    private final ReportConfigRepository configs = mock(ReportConfigRepository.class);
    private final ReportParameterRepository parameters = mock(ReportParameterRepository.class);
    private final ReportInstanceDuplicateGuard duplicates = mock(ReportInstanceDuplicateGuard.class);
    private final ReportInstanceRepository repo = mock(ReportInstanceRepository.class);
    private ReportInstanceServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReportInstanceServiceImpl(configs, parameters, null, null, null, null, duplicates, null, null, null, null, null);
        ReflectionTestUtils.setField(service, "repo", repo);
        doThrow(new ValidationException("trùng")).when(duplicates).check(any(), any(), any(), any());
    }

    @Test
    void báo_cáo_kiểm_trùng_khóa_định_nghĩa_trước_khi_kiểm() {
        ReportConfig config = config(1);
        when(configs.findById(57L)).thenReturn(Optional.of(config));
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of());

        assertThatThrownBy(() -> service.create(57L, 20L, "Chi cục DTNN khu vực I", Map.of())).hasMessage("trùng");

        InOrder order = inOrder(configs, duplicates);
        order.verify(configs).findByIdForUpdate(57L);
        order.verify(duplicates).check(config, 20L, "Chi cục DTNN khu vực I", Map.of());
    }

    @Test
    void báo_cáo_không_kiểm_trùng_thì_không_khóa() {
        when(configs.findById(57L)).thenReturn(Optional.of(config(0)));
        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of());

        assertThatThrownBy(() -> service.create(57L, 20L, "Chi cục", Map.of())).hasMessage("trùng");
        verify(configs, never()).findByIdForUpdate(any());
    }

    @Test
    void cấp_kho_bị_chặn_bằng_câu_riêng_của_báo_cáo_nếu_có() {
        when(configs.findById(57L)).thenReturn(Optional.of(config(1)));
        when(repo.findWarehouseLevel(30L)).thenReturn("BUILDING");

        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(view(
                "{\"minimumCreateLevel\":\"SITE\",\"minimumCreateMessage\":\"Đơn vị cấp Kho không được lập báo cáo.\"}")));
        assertThatThrownBy(() -> service.create(57L, 30L, "Kho Đông Anh", Map.of()))
                .hasMessage("Đơn vị cấp Kho không được lập báo cáo.");

        when(parameters.findByReportConfigIdAndStatus(57L, 1)).thenReturn(List.of(view("{\"minimumCreateLevel\":\"SITE\"}")));
        assertThatThrownBy(() -> service.create(57L, 30L, "Kho Đông Anh", Map.of()))
                .hasMessage("Kho không được phép lập báo cáo");
        verify(duplicates, never()).check(any(), any(), any(), any());
    }

    private static ReportConfig config(Integer checkDuplicate) {
        return ReportConfig.builder().reportConfigId(57L).code("CLBQG").checkDuplicate(checkDuplicate).build();
    }

    private static ReportParameter view(String reportView) {
        ReportParameter p = new ReportParameter();
        p.setHiddenName("p_OrgUnitId");
        p.setScriptOnChange("{\"reportParamRules\":1,\"reportView\":" + reportView + "}");
        return p;
    }
}
