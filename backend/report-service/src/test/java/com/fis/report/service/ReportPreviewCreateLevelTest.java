package com.fis.report.service;

import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportParameter;
import com.fis.report.model.ExportFormat;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.service.approval.ReportCodeContextLoader;
import com.fis.report.service.approval.ReportCodeGenerator;
import com.fis.report.service.approval.ReportQualitySignerNameResolver;
import com.fis.report.service.execution.ReportExecutionService;
import com.fis.report.service.impl.ReportInstanceDuplicateGuard;
import com.fis.report.service.impl.ReportPreviewService;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Xuất excel của popup Lập (chưa chọn nguồn) ở đơn vị cấp Kho bị chặn bằng câu riêng của báo cáo (spec 002 E-15). */
class ReportPreviewCreateLevelTest {

    @Test
    void xuấtExcelPopupLậpỞCấpKhoDùngCâuRiêngCủaBáoCáo() {
        ReportExecutionService execution = mock(ReportExecutionService.class);
        ReportInstanceRepository instances = mock(ReportInstanceRepository.class);
        ReportPreviewService service = new ReportPreviewService(execution, mock(ReportCodeGenerator.class),
                mock(ReportCodeContextLoader.class), mock(ReportInstanceDuplicateGuard.class), instances, null, null);
        ReportParameter org = new ReportParameter();
        org.setHiddenName("p_OrgUnitId");
        org.setIsOrgUnit(1);
        org.setScriptOnChange("{\"reportParamRules\":1,\"reportView\":{\"minimumCreateLevel\":\"SITE\","
                + "\"minimumCreateMessage\":\"Đơn vị cấp Kho không được lập báo cáo.\",\"sourceParams\":[\"p_NguonDL\"]}}");
        when(execution.getActiveReportByCode("CLBQG")).thenReturn(ReportConfig.builder().reportConfigId(57L).build());
        when(execution.getParameters(57L)).thenReturn(List.of(org));
        when(instances.findWarehouseLevel(30L)).thenReturn("BUILDING");
        Map<String, Object> values = new HashMap<>();
        values.put("p_OrgUnitId", 30);
        values.put("p_NguonDL", null);

        assertThatThrownBy(() -> service.export("CLBQG", values, ExportFormat.XLSX))
                .hasMessage("Đơn vị cấp Kho không được lập báo cáo.");
    }

    /** Spec 002 FR-044: biểu mẫu chưa lưu in họ tên người đang xem ở khối NGƯỜI LẬP BIỂU khi mẫu khai FIS_CREATOR_NAME. */
    @Test
    void xemChưaLưuInHọTênNgườiĐangXemKhiMẫuCầnVàKhôngTruyềnKhiMẫuKhôngKhai() {
        ReportExecutionService execution = mock(ReportExecutionService.class);
        ReportInstanceRepository instances = mock(ReportInstanceRepository.class);
        ReportPreviewService service = new ReportPreviewService(execution, mock(ReportCodeGenerator.class),
                mock(ReportCodeContextLoader.class), mock(ReportInstanceDuplicateGuard.class), instances, null, null);
        when(execution.getActiveReportByCode("CLBQG")).thenReturn(ReportConfig.builder().reportConfigId(57L).code("CLBQG").build());
        when(execution.getParameters(57L)).thenReturn(List.of());
        when(instances.findUserFullName("ck.lap")).thenReturn("Trần Thị B");
        Map<String, Object> values = Map.of("p_CHUKYBC", "Q");
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                        org.springframework.security.oauth2.jwt.Jwt.withTokenValue("t").header("alg", "none")
                                .claim("preferred_username", "ck.lap").build()));
        try {
            when(execution.templateDeclares("CLBQG", values, ReportExecutionService.CREATOR_NAME_PARAM)).thenReturn(true);
            service.export("CLBQG", values, ExportFormat.PDF);
            verify(execution).export("CLBQG", values, ExportFormat.PDF,
                    Map.of(ReportExecutionService.CREATOR_NAME_PARAM, "Trần Thị B"), null);

            when(execution.templateDeclares("CLBQG", values, ReportExecutionService.CREATOR_NAME_PARAM)).thenReturn(false);
            service.export("CLBQG", values, ExportFormat.XLSX);
            verify(execution).export("CLBQG", values, ExportFormat.XLSX);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }

    /** Spec 002 AC-060 (E-06): báo cáo bật scopeCheck — Xem / Xuất đơn vị ngoài phạm vi bị chặn, không chạy mẫu. */
    @Test
    void xemĐơnVịNgoàiPhạmViBịChặnKhiBáoCáoBậtScopeCheck() {
        ReportExecutionService execution = mock(ReportExecutionService.class);
        ReportInstanceService reportInstances = mock(ReportInstanceService.class);
        ReportPreviewService service = new ReportPreviewService(execution, mock(ReportCodeGenerator.class),
                mock(ReportCodeContextLoader.class), mock(ReportInstanceDuplicateGuard.class),
                mock(ReportInstanceRepository.class), null, reportInstances);
        ReportParameter orgParam = new ReportParameter();
        orgParam.setHiddenName("p_OrgUnitId");
        orgParam.setIsOrgUnit(1);
        orgParam.setScriptOnChange("{\"reportParamRules\":1,\"reportView\":{\"viewOnly\":true,\"scopeCheck\":true}}");
        when(execution.getActiveReportByCode("CLBQG")).thenReturn(ReportConfig.builder().reportConfigId(57L).code("CLBQG").build());
        when(execution.getParameters(57L)).thenReturn(List.of(orgParam));
        doThrow(new jakarta.validation.ValidationException("qualityReport.scope.denied"))
                .when(reportInstances).requireOrgInScope(30L);
        Map<String, Object> values = Map.of("p_OrgUnitId", 30);

        assertThatThrownBy(() -> service.export("CLBQG", values, ExportFormat.PDF))
                .hasMessage("qualityReport.scope.denied");
        verify(execution, never())
                .export(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyMap(),
                        org.mockito.ArgumentMatchers.any());
    }

    /** Báo cáo không bật scopeCheck: Xem / Xuất không kiểm phạm vi như cũ. */
    @Test
    void báoCáoKhôngBậtScopeCheckThìXemKhôngKiểmPhạmVi() {
        ReportExecutionService execution = mock(ReportExecutionService.class);
        ReportInstanceService reportInstances = mock(ReportInstanceService.class);
        ReportPreviewService service = new ReportPreviewService(execution, mock(ReportCodeGenerator.class),
                mock(ReportCodeContextLoader.class), mock(ReportInstanceDuplicateGuard.class),
                mock(ReportInstanceRepository.class), null, reportInstances);
        ReportParameter orgParam = new ReportParameter();
        orgParam.setHiddenName("p_OrgUnitId");
        orgParam.setIsOrgUnit(1);
        when(execution.getActiveReportByCode("CLGXK")).thenReturn(ReportConfig.builder().reportConfigId(5L).code("CLGXK").build());
        when(execution.getParameters(5L)).thenReturn(List.of(orgParam));
        Map<String, Object> values = Map.of("p_OrgUnitId", 30);

        service.export("CLGXK", values, ExportFormat.PDF);

        verifyNoInteractions(reportInstances);
        verify(execution).export("CLGXK", values, ExportFormat.PDF);
    }

    /** Biểu mẫu chưa lưu in họ tên Trưởng điểm kho theo luồng ký của đơn vị đang chọn khi mẫu khai FIS_HEAD_NAME. */
    @Test
    void xemChưaLưuInHọTênNgườiKýTheoĐơnVịĐangChọnKhiMẫuKhai() {
        ReportExecutionService execution = mock(ReportExecutionService.class);
        ReportInstanceRepository instances = mock(ReportInstanceRepository.class);
        ReportQualitySignerNameResolver signers = mock(ReportQualitySignerNameResolver.class);
        ReportPreviewService service = new ReportPreviewService(execution, mock(ReportCodeGenerator.class),
                mock(ReportCodeContextLoader.class), mock(ReportInstanceDuplicateGuard.class), instances, signers, null);
        ReportConfig config = ReportConfig.builder().reportConfigId(57L).code("CLBQG").build();
        ReportParameter orgParam = new ReportParameter();
        orgParam.setHiddenName("p_OrgUnitId");
        orgParam.setIsOrgUnit(1);
        when(execution.getActiveReportByCode("CLBQG")).thenReturn(config);
        when(execution.getParameters(57L)).thenReturn(List.of(orgParam));
        when(instances.findWarehouseLevel(9L)).thenReturn("SITE");
        when(signers.resolveWarehouse(config, 9L, "SITE", null))
                .thenReturn(new ReportQualitySignerNameResolver.SignerNames("", "Lê Văn Điểm"));
        Map<String, Object> values = Map.of("p_OrgUnitId", 9);
        when(execution.templateDeclares("CLBQG", values, ReportExecutionService.HEAD_NAME_PARAM)).thenReturn(true);

        service.export("CLBQG", values, ExportFormat.PDF);

        verify(execution).export("CLBQG", values, ExportFormat.PDF,
                Map.of(ReportExecutionService.HEAD_NAME_PARAM, "Lê Văn Điểm",
                        ReportExecutionService.CHECKER_NAME_PARAM, ""), null);
    }
}
