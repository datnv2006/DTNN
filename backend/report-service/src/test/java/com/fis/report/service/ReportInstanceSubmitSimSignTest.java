package com.fis.report.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.report.dto.ReportInstanceDto;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.approval.ReportApprovalService;
import com.fis.report.service.impl.ReportInstanceLifecycleService;
import com.fis.report.service.impl.ReportInstanceServiceImpl;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Phản hồi Gửi duyệt báo cáo thường mang cờ simSignRequired lấy từ engine (SIM bật + người gửi có bước mở). */
class ReportInstanceSubmitSimSignTest {

    private final ReportInstanceRepository repo = mock(ReportInstanceRepository.class);
    private final ReportApprovalService approval = mock(ReportApprovalService.class);
    private final ReportInstanceLifecycleService lifecycle = mock(ReportInstanceLifecycleService.class);
    // Gửi duyệt đọc cờ scopeCheck của báo cáo — mock rỗng = báo cáo không bật cờ.
    private final ReportParameterRepository parameters = mock(ReportParameterRepository.class);
    private final ReportInstanceServiceImpl service = new ReportInstanceServiceImpl(
            null, parameters, null, approval, null, lifecycle, null, null, null, null, null, null);

    ReportInstanceSubmitSimSignTest() {
        ReflectionTestUtils.setField(service, "repo", repo);
    }

    private ReportInstance instance() {
        ReportInstance i = ReportInstance.builder().reportInstanceId(51L).reportConfigId(7L).reportCode("CL/1").build();
        when(repo.findById(51L)).thenReturn(Optional.of(i));
        when(lifecycle.readParams(any())).thenReturn(Map.of());
        when(approval.submit(eq(51L), any())).thenReturn(i);
        return i;
    }

    @Test
    void simBatVaNguoiGuiCoBuocMo_coBatTrue() {
        ReportInstance i = instance();
        when(approval.simSignRequired(i, null)).thenReturn(true);

        ReportInstanceDto dto = service.submit(51L);

        assertThat(dto.isSimSignRequired()).isTrue();
    }

    @Test
    void simTatHoacKhongCoBuocMo_coFalse() {
        ReportInstance i = instance();
        when(approval.simSignRequired(i, null)).thenReturn(false);

        assertThat(service.submit(51L).isSimSignRequired()).isFalse();
    }
}
