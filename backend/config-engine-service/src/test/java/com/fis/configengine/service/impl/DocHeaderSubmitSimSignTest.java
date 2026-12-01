package com.fis.configengine.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.mapper.DocHeaderMapper;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocConfiguredAccessService;
import com.fis.configengine.service.DocTemplateRenderService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.StockPostingService;
import com.fis.configengine.service.approval.DocApprovalEngineAdapter;
import com.fis.configengine.service.approval.DocApprovalMethodService;
import com.fis.configengine.service.approval.DocChosenSigners;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Gửi duyệt ký trong hệ thống: phản hồi mang cờ {@code simSignRequired} lấy từ engine (SIM bật + người gửi có bước mở). */
class DocHeaderSubmitSimSignTest {

    private final DocHeaderServiceImpl service = mock(DocHeaderServiceImpl.class, CALLS_REAL_METHODS);
    private final ApprovalEngine engine = mock(ApprovalEngine.class);
    private final DocApprovalMethodService methods = mock(DocApprovalMethodService.class);
    private final DocApprovalEngineAdapter adapter = mock(DocApprovalEngineAdapter.class);
    private final ApprovalTarget target = ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(12L)
            .processKey("p1").displayCode("BB/1").build();
    private final DocHeader entity = DocHeader.builder().docHeaderId(12L).docTypeCode("BBKN").processKey("p1").build();

    @BeforeEach
    void wire() {
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setCode("BBKN");
        config.setRequireApproval(1);
        DocTypeConfigService configService = mock(DocTypeConfigService.class);
        when(configService.fetch("BBKN")).thenReturn(config);
        DocTemplateRenderService render = mock(DocTemplateRenderService.class);
        when(render.currentFileKey(eq(12L), any())).thenReturn("import/f.pdf");
        DocHeaderRepository repo = mock(DocHeaderRepository.class);
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        DocHeaderMapper mapper = mock(DocHeaderMapper.class);
        when(mapper.toDto(any())).thenReturn(new DocHeaderDto());
        when(adapter.target(any(), eq("p1"), any())).thenReturn(target);
        when(engine.submit(any(), any(), any())).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.PENDING, "import/f.pdf", "pi-1", List.of()));

        ReflectionTestUtils.setField(service, "approvalMethods", methods);
        ReflectionTestUtils.setField(service, "repo", repo);
        ReflectionTestUtils.setField(service, "docTypeConfigService", configService);
        ReflectionTestUtils.setField(service, "docTemplateRenderService", render);
        ReflectionTestUtils.setField(service, "approvalEngine", engine);
        ReflectionTestUtils.setField(service, "approvalAdapter", adapter);
        ReflectionTestUtils.setField(service, "stockPostingService", mock(StockPostingService.class));
        ReflectionTestUtils.setField(service, "docHeaderMapper", mapper);
        ReflectionTestUtils.setField(service, "workflow", mock(DocWorkflowSupport.class));
        ReflectionTestUtils.setField(service, "access", mock(DocConfiguredAccessService.class));
        ReflectionTestUtils.setField(service, "docTypePolicyService", mock(DocTypePolicyService.class));
        ReflectionTestUtils.setField(service, "executionStatus", mock(DocExecutionStatusService.class));
    }

    private DocHeaderDto submit() {
        return submit("SIM");
    }

    private DocHeaderDto submit(String signMethod) {
        return ReflectionTestUtils.invokeMethod(service, "submitInternal", entity, signMethod);
    }

    @Test
    @DisplayName("SIM bật và người gửi còn bước mở: simSignRequired=true")
    void simBat_nguoiGuiCoBuocMo_true() {
        when(engine.simSignRequired(target)).thenReturn(true);

        DocHeaderDto dto = submit();

        assertThat(dto.isSimSignRequired()).isTrue();
    }

    @Test
    @DisplayName("SIM tắt hoặc người gửi không có bước mở: simSignRequired=false")
    void simTat_hoacKhongCoBuocMo_false() {
        when(engine.simSignRequired(target)).thenReturn(false);

        assertThat(submit().isSimSignRequired()).isFalse();
        // mode LENIENT: chỉ đọc bước mở, không kiểm lại toàn bộ người ký như lúc gửi
        verify(adapter).target(any(), eq("p1"), eq(DocChosenSigners.Mode.LENIENT));
    }

    @Test
    @DisplayName("Chọn REMOTE: không bắt ký SIM dù engine báo có bước mở; policy theo hình thức được truyền cho engine")
    void remote_khongYeuCauKySim_vaTruyenPolicy() {
        com.fis.approval.engine.ApprovalMethodPolicy remote =
                new com.fis.approval.engine.ApprovalMethodPolicy(false, null, "REMOTE");
        when(methods.submitPolicy("REMOTE")).thenReturn(remote);
        when(engine.simSignRequired(target)).thenReturn(true);

        assertThat(submit("REMOTE").isSimSignRequired()).isFalse();
        verify(engine).submit(any(), any(), eq(remote));
    }

    @Test
    @DisplayName("Chọn SIM: truyền policy hoãn ký bước người gửi cho engine")
    void sim_truyenPolicyHoanKy() {
        com.fis.approval.engine.ApprovalMethodPolicy sim = new com.fis.approval.engine.ApprovalMethodPolicy(true, null, null);
        when(methods.submitPolicy("SIM")).thenReturn(sim);
        when(engine.simSignRequired(target)).thenReturn(true);

        assertThat(submit("SIM").isSimSignRequired()).isTrue();
        verify(engine).submit(any(), any(), eq(sim));
    }
}
