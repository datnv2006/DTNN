package com.fis.report.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.sim.SimSignContext;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.sim.SimSignSaved;
import com.fis.approval.store.SignatureStore;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.dto.ReportQualityUnitDto;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportQualityRepository;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.service.ReportQualityScopeService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Ký SIM bản báo cáo: 2 màn dùng chung bước lưu, khác nhau ở cách nạp bản + cấp đơn vị lập. */
class ReportSimSignFlowTest {

    private static final String TX = "cda84e76-44e8-4030-84ea-f3673e40bb78";
    private static final String REF = "ref:v0123456789ab";

    private final ReportApprovalService approvalService = mock(ReportApprovalService.class);
    private final ApprovalEngine engine = mock(ApprovalEngine.class);
    private final SignatureStore store = mock(SignatureStore.class);
    private final ReportQualityRepository lockRepo = mock(ReportQualityRepository.class);
    private final ReportInstanceRepository instanceRepo = mock(ReportInstanceRepository.class);
    private final ReportConfigRepository configRepo = mock(ReportConfigRepository.class);
    private final FunctionPermissionService permission = mock(FunctionPermissionService.class);
    private final ReportQualityScopeService scope = mock(ReportQualityScopeService.class);

    private final ReportInstanceSimSignFlow plain = new ReportInstanceSimSignFlow(approvalService, engine, store, lockRepo, instanceRepo);
    private final QualityReportSimSignFlow quality = new QualityReportSimSignFlow(approvalService, engine, store, lockRepo,
            configRepo, permission, scope);

    private ReportInstance instance;
    private final ApprovalTarget target = ApprovalTarget.builder().ownerTable("REPORT_INSTANCE").ownerId(51L)
            .fileKey("report/f.pdf").displayCode("CLGXK/004").build();

    @BeforeEach
    void setUp() {
        instance = ReportInstance.builder().reportInstanceId(51L).reportConfigId(7L).orgId(16L)
                .approvalStatus(ApprovalStatus.PENDING).currentFileKey("report/f.pdf").build();
        when(instanceRepo.findById(51L)).thenReturn(Optional.of(instance));
        when(lockRepo.findById(51L)).thenReturn(Optional.of(instance));
        when(lockRepo.findByIdForUpdate(51L)).thenReturn(Optional.of(instance));
        when(configRepo.findById(7L)).thenReturn(Optional.of(ReportConfig.builder().code("CLGXK").build()));
        when(scope.requireInScope(16L)).thenReturn(new ReportQualityUnitDto(16L, "DK", "Điểm kho", "SITE", 3L, null));
        when(engine.currentStep(any())).thenReturn(new ApprovalEngine.Step("t1", "truongDiemKho", "Trưởng điểm kho"));
    }

    private static SimSignException thrown(Runnable call) {
        try {
            call.run();
        } catch (SimSignException e) {
            return e;
        }
        throw new AssertionError("không ném SimSignException");
    }

    @Test
    void baoCaoThuong_prepare_quyTrinhTheoCauHinh_khongCoCap() {
        when(approvalService.simTarget(instance, null)).thenReturn(target);

        SimSignContext ctx = plain.prepare(51L);

        assertThat(ctx.sourceRef()).matches("REPORT_INSTANCE:51:truongDiemKho:v[0-9a-f]{12}");
        assertThat(ctx.stepName()).isEqualTo("Trưởng điểm kho");
        verify(scope, never()).requireInScope(anyLong());
    }

    @Test
    void baoCaoChatLuong_prepare_quyTrinhTheoCapDonViLapCuaBan() {
        when(approvalService.simTarget(instance, "SITE")).thenReturn(target);

        SimSignContext ctx = quality.prepare(51L);

        assertThat(ctx.sourceRef()).matches("REPORT_INSTANCE:51:truongDiemKho:v[0-9a-f]{12}");
        verify(permission).require("CLGXK");
        verify(scope).requireInScope(16L);
    }

    @Test
    void baoCaoChatLuong_ngoaiPhamViDonVi_chanTruocKhiDoBuoc() {
        doThrow(new SimSignException(HttpStatus.FORBIDDEN, "X", "qualityReport.scope.denied")).when(scope).requireInScope(16L);

        assertThat(thrown(() -> quality.prepare(51L)).status()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(engine, never()).currentStep(any());
    }

    @Test
    void banKhongConChoDuyet_409() {
        instance.setApprovalStatus(ApprovalStatus.APPROVED);

        assertThat(thrown(() -> plain.prepare(51L)).status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(thrown(() -> quality.prepare(51L)).status()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void khongTimThayBan_404() {
        when(instanceRepo.findById(99L)).thenReturn(Optional.empty());
        when(lockRepo.findById(99L)).thenReturn(Optional.empty());

        assertThat(thrown(() -> plain.prepare(99L)).status()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(thrown(() -> quality.prepare(99L)).status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void complete_baoCaoThuong_goiApproveSimSignedKhongCap() {
        ReportInstance after = ReportInstance.builder().reportInstanceId(51L).approvalStatus(ApprovalStatus.APPROVED)
                .currentFileKey("report/sim.pdf").build();
        when(approvalService.approveSimSigned(51L, null, REF, "report/sim.pdf", TX, "S1")).thenReturn(after);

        SimSignSaved saved = plain.complete(51L, REF, "report/sim.pdf", TX, "S1");

        assertThat(saved.trangThai()).isEqualTo("APPROVED");
        assertThat(saved.fileKey()).isEqualTo("report/sim.pdf");
    }

    @Test
    void complete_baoCaoChatLuong_truyenCapDonViLap() {
        ReportInstance after = ReportInstance.builder().reportInstanceId(51L).approvalStatus(ApprovalStatus.PENDING)
                .currentFileKey("report/sim.pdf").build();
        when(approvalService.approveSimSigned(51L, "SITE", REF, "report/sim.pdf", TX, null)).thenReturn(after);

        SimSignSaved saved = quality.complete(51L, REF, "report/sim.pdf", TX, null);

        assertThat(saved.trangThai()).isEqualTo("PENDING");
    }

    @Test
    void complete_extRefDaCo_traBanDaLuu_khongKyLanHai() {
        when(store.hasExtRef("REPORT_INSTANCE", 51L, TX)).thenReturn(true);
        instance.setApprovalStatus(ApprovalStatus.APPROVED);

        SimSignSaved saved = plain.complete(51L, REF, "report/second.pdf", TX, null);

        assertThat(saved.trangThai()).isEqualTo("APPROVED");
        assertThat(saved.fileKey()).isEqualTo("report/f.pdf");
        verify(approvalService, never()).approveSimSigned(any(), any(), any(), any(), any(), any());
    }

    @Test
    void current_traTrangThaiHienTai() {
        assertThat(plain.current(51L, TX).trangThai()).isEqualTo("PENDING");
    }
}
