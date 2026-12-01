package com.fis.report.service;

import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.model.ExportFormat;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.service.approval.ReportQualitySignerNameResolver;
import com.fis.report.service.execution.ReportExecutionService;
import com.fis.report.service.impl.ReportInstanceLifecycleService;
import com.fis.report.service.impl.ReportInstanceServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.Map;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReportInstanceSnapshotExportTest {
    @Test void existingLossReportExportsItsSnapshotWithoutCreatingOrRenumbering() {
        var configs=mock(ReportConfigRepository.class);
        var repo=mock(ReportInstanceRepository.class);
        var execution=mock(ReportExecutionService.class);
        var lifecycle=mock(ReportInstanceLifecycleService.class);
        var service=new ReportInstanceServiceImpl(configs,null,execution,null,null,lifecycle,null,null,null,null,null,null);
        ReflectionTestUtils.setField(service,"repo",repo);
        var instance=ReportInstance.builder().reportInstanceId(77L).reportConfigId(35L).reportCode("HHG/007/2025/CC-HN").build();
        var config=ReportConfig.builder().reportConfigId(35L).code("HHG").exportExcel(1).build();
        Map<String,Object> oldParams=Map.of("p_NamNhap","01/01/2024","p_NamXuat","01/01/2025");
        when(repo.findById(77L)).thenReturn(Optional.of(instance));when(configs.findById(35L)).thenReturn(Optional.of(config));
        when(lifecycle.readParams(instance)).thenReturn(oldParams);
        when(execution.templateDeclares("HHG",oldParams,ReportExecutionService.INSTANCE_PARAM)).thenReturn(true);
        var builtIns=Map.<String,Object>of(ReportExecutionService.INSTANCE_PARAM,77L,ReportExecutionService.REPORT_CODE_PARAM,"HHG/007/2025/CC-HN");
        var result=new ReportExecutionService.ExportResult(new byte[]{1},ExportFormat.XLSX.mimeType(),"saved.xlsx");
        when(execution.export("HHG",oldParams,ExportFormat.XLSX,builtIns,null)).thenReturn(result);
        assertThat(service.exportSnapshot(77L,ExportFormat.XLSX)).isSameAs(result);
        verify(execution).export("HHG",oldParams,ExportFormat.XLSX,builtIns,null);
        verify(repo,never()).save(any());
    }

    /** Spec 002 FR-044: mẫu khai FIS_CREATOR_NAME thì bản đã lưu in họ tên NGƯỜI LẬP, không phải người đang xuất. */
    @Test void savedReportPrintsItsCreatorNameWhenTheTemplateAsksForIt() {
        var configs=mock(ReportConfigRepository.class);
        var repo=mock(ReportInstanceRepository.class);
        var execution=mock(ReportExecutionService.class);
        var lifecycle=mock(ReportInstanceLifecycleService.class);
        var service=new ReportInstanceServiceImpl(configs,null,execution,null,null,lifecycle,null,null,null,null,null,null);
        ReflectionTestUtils.setField(service,"repo",repo);
        var instance=ReportInstance.builder().reportInstanceId(78L).reportConfigId(57L).reportCode("CLBQG/001/2025/CCKVI-KTBQ")
                .createdBy("lap01").build();
        var config=ReportConfig.builder().reportConfigId(57L).code("CLBQG").exportExcel(1).build();
        Map<String,Object> params=Map.of("p_CHUKYBC","Q");
        when(repo.findById(78L)).thenReturn(Optional.of(instance));when(configs.findById(57L)).thenReturn(Optional.of(config));
        when(lifecycle.readParams(instance)).thenReturn(params);
        when(execution.templateDeclares("CLBQG",params,ReportExecutionService.INSTANCE_PARAM)).thenReturn(true);
        when(execution.templateDeclares("CLBQG",params,ReportExecutionService.CREATOR_NAME_PARAM)).thenReturn(true);
        when(repo.findUserFullName("lap01")).thenReturn("Nguyễn Văn A");
        var builtIns=Map.<String,Object>of(ReportExecutionService.INSTANCE_PARAM,78L,ReportExecutionService.REPORT_CODE_PARAM,
                "CLBQG/001/2025/CCKVI-KTBQ",ReportExecutionService.CREATOR_NAME_PARAM,"Nguyễn Văn A");
        var result=new ReportExecutionService.ExportResult(new byte[]{1},ExportFormat.XLSX.mimeType(),"saved.xlsx");
        when(execution.export("CLBQG",params,ExportFormat.XLSX,builtIns,null)).thenReturn(result);
        assertThat(service.exportSnapshot(78L,ExportFormat.XLSX)).isSameAs(result);

        when(repo.findUserFullName("lap01")).thenReturn(null);
        var byUsername=new java.util.HashMap<>(builtIns);byUsername.put(ReportExecutionService.CREATOR_NAME_PARAM,"lap01");
        when(execution.export("CLBQG",params,ExportFormat.XLSX,byUsername,null)).thenReturn(result);
        assertThat(service.exportSnapshot(78L,ExportFormat.XLSX)).isSameAs(result);
    }

    /** Mẫu khai FIS_HEAD_NAME / FIS_CHECKER_NAME thì in họ tên người ký theo luồng ký của nút kho lập bản. */
    @Test void savedReportPrintsSignerNamesWhenTheTemplateAsksForThem() {
        var configs=mock(ReportConfigRepository.class);
        var repo=mock(ReportInstanceRepository.class);
        var execution=mock(ReportExecutionService.class);
        var lifecycle=mock(ReportInstanceLifecycleService.class);
        var signers=mock(ReportQualitySignerNameResolver.class);
        var parameters=mock(com.fis.report.repository.ReportParameterRepository.class);
        var service=new ReportInstanceServiceImpl(configs,parameters,execution,null,null,lifecycle,null,null,null,null,null,signers);
        ReflectionTestUtils.setField(service,"repo",repo);
        var instance=ReportInstance.builder().reportInstanceId(79L).reportConfigId(57L).orgId(9L)
                .reportCode("CLBQG/002/2026/DK-HN-01").build();
        var config=ReportConfig.builder().reportConfigId(57L).code("CLBQG").exportExcel(1).build();
        Map<String,Object> params=Map.of("p_CHUKYBC","Q");
        when(repo.findById(79L)).thenReturn(Optional.of(instance));when(configs.findById(57L)).thenReturn(Optional.of(config));
        when(lifecycle.readParams(instance)).thenReturn(params);
        when(execution.templateDeclares("CLBQG",params,ReportExecutionService.INSTANCE_PARAM)).thenReturn(true);
        when(execution.templateDeclares("CLBQG",params,ReportExecutionService.HEAD_NAME_PARAM)).thenReturn(true);
        when(repo.findWarehouseLevel(9L)).thenReturn("SITE");
        when(signers.resolveWarehouse(config,9L,"SITE",79L))
                .thenReturn(new ReportQualitySignerNameResolver.SignerNames("","Lê Văn Điểm"));
        var builtIns=Map.<String,Object>of(ReportExecutionService.INSTANCE_PARAM,79L,ReportExecutionService.REPORT_CODE_PARAM,
                "CLBQG/002/2026/DK-HN-01",ReportExecutionService.HEAD_NAME_PARAM,"Lê Văn Điểm",
                ReportExecutionService.CHECKER_NAME_PARAM,"");
        var result=new ReportExecutionService.ExportResult(new byte[]{1},ExportFormat.XLSX.mimeType(),"saved.xlsx");
        when(execution.export("CLBQG",params,ExportFormat.XLSX,builtIns,null)).thenReturn(result);
        assertThat(service.exportSnapshot(79L,ExportFormat.XLSX)).isSameAs(result);
    }
}
