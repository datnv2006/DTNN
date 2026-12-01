package com.fis.report.service.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.util.List;

import com.fis.core.helper.MessageHelper;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportParameter;
import com.fis.report.repository.ReportParameterRepository;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Cờ {@code reportView.genericExecutionError}: lỗi kỹ thuật khi chạy báo cáo không lộ chi tiết (spec 003 FR-014a). */
class ReportExecutionGenericErrorTest {

    private static final String GENERIC = "Không thể thực hiện thao tác. Vui lòng thử lại sau.";
    private static final Long CONFIG_ID = 70L;

    private final ReportParameterRepository parameterRepository = mock(ReportParameterRepository.class);
    private final MessageHelper messageHelper = mock(MessageHelper.class);
    private final ReportExecutionService service = new ReportExecutionService(
            null, parameterRepository, null, null, null, null, null, null, messageHelper);
    private final ReportConfig report = new ReportConfig();

    @BeforeEach
    void setUp() {
        report.setReportConfigId(CONFIG_ID);
        when(messageHelper.getMessage("reportExecution.genericFailed")).thenReturn(GENERIC);
        when(messageHelper.getMessage(eq("reportExecution.failed"), any()))
                .thenAnswer(inv -> "Thực thi báo cáo thất bại: " + ((Object[]) inv.getRawArguments()[1])[0]);
    }

    private void parameters(String scriptOnChange) {
        ReportParameter p = new ReportParameter();
        p.setHiddenName("p_OrgUnitId");
        p.setScriptOnChange(scriptOnChange);
        when(parameterRepository.findByReportConfigIdAndStatusOrderByPositionXAscPositionYAsc(CONFIG_ID, 1))
                .thenReturn(List.of(p));
    }

    private static Exception oracle(int code, String text) {
        return new RuntimeException("fill", new SQLException(text, "65000", code));
    }

    @Test
    void batCoLoiKyThuatThiHienCauChungKhongLoChiTiet() {
        parameters("{\"reportParamRules\":1,\"reportView\":{\"genericExecutionError\":true}}");
        Exception error = oracle(4063, "ORA-04063: package body \"DTNN.PCK_RPT_QUALITY_RECEIPT\" has errors");

        ValidationException result = service.executionFailure(report, error);

        assertThat(result.getMessage()).isEqualTo(GENERIC).doesNotContain("ORA-").doesNotContain("PCK_");
    }

    @Test
    void batCoLoiNghiepVuThiVanHienNguyenCau() {
        parameters("{\"reportParamRules\":1,\"reportView\":{\"genericExecutionError\":true}}");
        Exception error = oracle(20001, "ORA-20001: Chưa có báo cáo đã duyệt của đơn vị cấp dưới đợt nhập Đợt 1.");

        ValidationException result = service.executionFailure(report, error);

        assertThat(result.getMessage()).isEqualTo("Chưa có báo cáo đã duyệt của đơn vị cấp dưới đợt nhập Đợt 1.");
    }

    @Test
    void khongBatCoThiGiuCauCu() {
        parameters("{\"reportParamRules\":1,\"reportView\":{\"scopeCheck\":true}}");
        Exception error = oracle(4063, "ORA-04063: package body has errors");

        ValidationException result = service.executionFailure(report, error);

        assertThat(result.getMessage()).startsWith("Thực thi báo cáo thất bại: ").contains("ORA-04063");
    }
}
