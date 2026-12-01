package com.fis.report.service;

import com.fis.core.helper.MessageHelper;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.entity.ReportParameter;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.execution.ReportExecutionService;
import com.fis.report.service.impl.ReportInstanceDuplicateGuard;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CHECK_DUPLICATE (09/10): kiểm 09/10 trên .72 cho thấy Lập 2 lần cùng điều kiện ở 4 báo cáo muối đều tạo được bản thứ
 * 2. Khoá trùng = ORG_ID + giá trị các tham số popup Lập (bỏ SEARCH, ẩn, tham số Đơn vị).
 */
class ReportInstanceDuplicateGuardTest {

    private static final long CFG = 40L;
    private static final long ORG = 16L;

    private ReportInstanceRepository instanceRepository;
    private ReportInstanceDuplicateGuard guard;

    @BeforeEach
    void setUp() {
        instanceRepository = mock(ReportInstanceRepository.class);
        ReportParameterRepository parameterRepository = mock(ReportParameterRepository.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        when(messageHelper.getMessage(anyString(), any(Object[].class))).thenAnswer(inv -> inv.getArgument(0));
        when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(parameterRepository.findByReportConfigIdAndStatus(CFG, 1)).thenReturn(List.of(
                param("p_OrgUnitId", "BOTH", 0, 1),
                param("p_TIME", null, 0, 0),
                param("p_CHUKYBC", "BOTH", 0, 0),
                param("p_DotNhap", "CREATE", 0, 0),
                param("p_TrangThai", "SEARCH", 0, 0),
                param("p_NguoiLap", "BOTH", 1, 0)));
        guard = new ReportInstanceDuplicateGuard(instanceRepository, parameterRepository, messageHelper,
                mock(ReportExecutionService.class));
    }

    private static ReportParameter param(String name, String usage, int hidden, int orgUnit) {
        ReportParameter p = new ReportParameter();
        p.setHiddenName(name);
        p.setName(name);
        p.setParamUsage(usage);
        p.setHidden(hidden);
        p.setIsOrgUnit(orgUnit);
        return p;
    }

    private static ReportConfig config(Integer checkDuplicate) {
        ReportConfig c = new ReportConfig();
        c.setReportConfigId(CFG);
        c.setName("Báo cáo chất lượng muối nhập kho");
        c.setCheckDuplicate(checkDuplicate);
        return c;
    }

    private static ReportInstance existing(String paramJson) {
        ReportInstance e = new ReportInstance();
        e.setReportInstanceId(77L);
        e.setReportCode("CLMNK/001/2025/CC-HN");
        e.setApprovalStatus("APPROVED");
        e.setParamJson(paramJson);
        return e;
    }

    private static Map<String, Object> request(String dotNhap) {
        Map<String, Object> p = new HashMap<>();
        p.put("p_OrgUnitId", 16);
        p.put("p_TIME", "01/01/2025");
        p.put("p_CHUKYBC", "N");
        p.put("p_DotNhap", dotNhap);
        p.put("p_TrangThai", null);
        p.put("p_NguoiLap", "Người khác");
        return p;
    }

    private void givenExisting(ReportInstance... rows) {
        when(instanceRepository.findByReportConfigIdAndOrgIdAndApprovalStatusIn(eq(CFG), eq(ORG), any()))
                .thenReturn(List.of(rows));
    }

    @Test
    void sameCreateParams_isBlocked() {
        givenExisting(existing("{\"p_OrgUnitId\":\"16\",\"p_TIME\":\"01/01/2025\",\"p_CHUKYBC\":\"N\",\"p_DotNhap\":1,"
                + "\"p_TrangThai\":\"ALL\",\"p_NguoiLap\":\"Nguyễn A\"}"));
        ReportConfig config = config(1);
        Map<String, Object> request = request("1");

        assertThatThrownBy(() -> guard.check(config, ORG, "Nhà kho A2", request))
                .isInstanceOf(ValidationException.class)
                .hasMessage("reportInstance.create.duplicate");
    }

    @Test
    void differentCreateParam_isAllowed() {
        givenExisting(existing("{\"p_TIME\":\"01/01/2025\",\"p_CHUKYBC\":\"N\",\"p_DotNhap\":\"1\"}"));

        assertThatCode(() -> guard.check(config(1), ORG, "Nhà kho A2", request("2"))).doesNotThrowAnyException();
    }

    @Test
    void flagOff_skipsLookup() {
        guard.check(config(null), ORG, "Nhà kho A2", request("1"));
        guard.check(config(0), ORG, "Nhà kho A2", request("1"));

        verify(instanceRepository, never()).findByReportConfigIdAndOrgIdAndApprovalStatusIn(anyLong(), anyLong(), any());
    }

    @Test
    void configuredMessageNamesUnitPeriodAndItsDateRange() {
        ReportParameterRepository parameters = mock(ReportParameterRepository.class);
        MessageHelper messages = mock(MessageHelper.class);
        ReportParameter period = param("p_CHUKYBC", "BOTH", 0, 0);
        period.setScriptOnChange("{\"reportParamRules\":1,\"reportView\":{\"duplicateMessage\":"
                + "\"Đã tồn tại báo cáo của {org} kỳ báo cáo {period} từ ngày {from} đến ngày {to}.\"}}");
        when(parameters.findByReportConfigIdAndStatus(CFG, 1)).thenReturn(List.of(
                param("p_OrgUnitId", "BOTH", 0, 1), period, param("p_TIME", "BOTH", 0, 0)));
        ReportInstanceDuplicateGuard configured = new ReportInstanceDuplicateGuard(instanceRepository, parameters, messages,
                mock(ReportExecutionService.class));

        givenExisting(existing("{\"p_CHUKYBC\":\"Q\",\"p_TIME\":\"01/10/2025\"}"));
        assertThatThrownBy(() -> configured.check(config(1), ORG, "Chi cục DTNN khu vực I",
                Map.of("p_CHUKYBC", "Q", "p_TIME", "01/10/2025")))
                .hasMessage("Đã tồn tại báo cáo của Chi cục DTNN khu vực I kỳ báo cáo Quý IV/2025"
                        + " từ ngày 01/10/2025 đến ngày 31/12/2025.");

        givenExisting(existing("{\"p_CHUKYBC\":\"T\",\"p_TIME\":\"01/02/2026\"}"));
        assertThatThrownBy(() -> configured.check(config(1), ORG, "Điểm kho ĐK1.KV1",
                Map.of("p_CHUKYBC", "T", "p_TIME", "01/02/2026")))
                .hasMessage("Đã tồn tại báo cáo của Điểm kho ĐK1.KV1 kỳ báo cáo Tháng 02/2026"
                        + " từ ngày 01/02/2026 đến ngày 28/02/2026.");
    }

    @Test
    void configuredMessageNamesParameterLabel() {
        ReportExecutionService execution = mock(ReportExecutionService.class);
        when(execution.fetchParamOptions(eq("CLGNK"), eq("p_DotNhap"), any()))
                .thenReturn(List.of(Map.of("VALUE", "DOT2", "LABEL", "Đợt 2"), Map.of("VALUE", "DOT1", "LABEL", "Đợt 1")));
        ReportInstanceDuplicateGuard configured = clgnkGuard(execution);
        givenExisting(existing("{\"p_CHUKYBC\":\"N\",\"p_TIME\":\"01/01/2026\",\"p_DotNhap\":\"DOT1\"}"));
        ReportConfig config = clgnkConfig();
        Map<String, Object> request = Map.of("p_CHUKYBC", "N", "p_TIME", "01/01/2026", "p_DotNhap", "DOT1");

        assertThatThrownBy(() -> configured.check(config, ORG, "Điểm kho Phụng Thượng", request))
                .hasMessage("Đã tồn tại báo cáo của Điểm kho Phụng Thượng kỳ báo cáo Năm 2026 đợt nhập Đợt 1.");
    }

    @Test
    void configuredMessageFallsBackToValueWhenLabelLookupFails() {
        ReportExecutionService execution = mock(ReportExecutionService.class);
        when(execution.fetchParamOptions(eq("CLGNK"), eq("p_DotNhap"), any()))
                .thenThrow(new IllegalStateException("nguồn lỗi"));
        ReportInstanceDuplicateGuard configured = clgnkGuard(execution);
        givenExisting(existing("{\"p_CHUKYBC\":\"N\",\"p_TIME\":\"01/01/2026\",\"p_DotNhap\":\"DOT1\"}"));
        ReportConfig config = clgnkConfig();
        Map<String, Object> request = Map.of("p_CHUKYBC", "N", "p_TIME", "01/01/2026", "p_DotNhap", "DOT1");

        assertThatThrownBy(() -> configured.check(config, ORG, "Điểm kho Phụng Thượng", request))
                .hasMessage("Đã tồn tại báo cáo của Điểm kho Phụng Thượng kỳ báo cáo Năm 2026 đợt nhập DOT1.");
    }

    @Test
    void configuredMessageWithoutParamPlaceholderDoesNotLookUpOptions() {
        ReportExecutionService execution = mock(ReportExecutionService.class);
        ReportParameterRepository parameters = mock(ReportParameterRepository.class);
        ReportParameter period = param("p_CHUKYBC", "BOTH", 0, 0);
        period.setScriptOnChange("{\"reportParamRules\":1,\"reportView\":{\"duplicateMessage\":"
                + "\"Đã tồn tại báo cáo của {org} kỳ báo cáo {period}.\"}}");
        when(parameters.findByReportConfigIdAndStatus(CFG, 1)).thenReturn(List.of(period, param("p_TIME", "BOTH", 0, 0)));
        ReportInstanceDuplicateGuard configured = new ReportInstanceDuplicateGuard(instanceRepository, parameters,
                mock(MessageHelper.class), execution);
        givenExisting(existing("{\"p_CHUKYBC\":\"N\",\"p_TIME\":\"01/01/2026\"}"));
        ReportConfig config = clgnkConfig();
        Map<String, Object> request = Map.of("p_CHUKYBC", "N", "p_TIME", "01/01/2026");

        assertThatThrownBy(() -> configured.check(config, ORG, "Chi cục A", request))
                .hasMessage("Đã tồn tại báo cáo của Chi cục A kỳ báo cáo Năm 2026.");
        verify(execution, never()).fetchParamOptions(anyString(), anyString(), any());
    }

    /** Guard của CLGNK: câu trùng có {@code {param:p_DotNhap}}, Đợt nhập là ô chọn VALUE / LABEL. */
    private ReportInstanceDuplicateGuard clgnkGuard(ReportExecutionService execution) {
        ReportParameterRepository parameters = mock(ReportParameterRepository.class);
        ReportParameter org = param("p_OrgUnitId", "BOTH", 0, 1);
        org.setScriptOnChange("{\"reportParamRules\":1,\"reportView\":{\"duplicateMessage\":"
                + "\"Đã tồn tại báo cáo của {org} kỳ báo cáo {period} đợt nhập {param:p_DotNhap}.\"}}");
        ReportParameter batch = param("p_DotNhap", "BOTH", 0, 0);
        batch.setBindingValue("VALUE");
        batch.setBindingLabel("LABEL");
        when(parameters.findByReportConfigIdAndStatus(CFG, 1)).thenReturn(List.of(
                org, param("p_CHUKYBC", "BOTH", 0, 0), param("p_TIME", "BOTH", 0, 0), batch));
        return new ReportInstanceDuplicateGuard(instanceRepository, parameters, mock(MessageHelper.class), execution);
    }

    private static ReportConfig clgnkConfig() {
        ReportConfig c = config(1);
        c.setCode("CLGNK");
        return c;
    }

    @Test
    void onlyActiveStatusesAreCandidates() {
        givenExisting();
        guard.check(config(1), ORG, "Nhà kho A2", request("1"));

        verify(instanceRepository).findByReportConfigIdAndOrgIdAndApprovalStatusIn(CFG, ORG,
                List.of("DRAFT", "PENDING", "APPROVED"));
    }
}
