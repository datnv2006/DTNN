package com.fis.report.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.sign.DocumentSignerRegistry;
import com.fis.core.helper.MessageHelper;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.DocSignatureRepository;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.bpm.client.service.TaskFacadeService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** {@code approveSimSigned} đi CÙNG đường Phê duyệt cũ: đúng khoá quy trình, áp kết quả lên bản, lưu. */
class ReportApprovalSimSignedTest {

    private final ReportInstanceRepository instances = mock(ReportInstanceRepository.class);
    private final ReportConfigRepository configs = mock(ReportConfigRepository.class);
    private final ApprovalEngine engine = mock(ApprovalEngine.class);
    private final ReportApprovalService service = new ReportApprovalService(instances, configs,
            mock(DocSignatureRepository.class), mock(DocumentSignerRegistry.class), mock(ReportCodeGenerator.class),
            mock(ReportCodeContextLoader.class), engine, mock(TaskFacadeService.class), mock(MessageHelper.class));

    private ReportInstance instance;

    @BeforeEach
    void setUp() {
        instance = ReportInstance.builder().reportInstanceId(51L).reportConfigId(7L).orgId(16L)
                .approvalStatus(ApprovalStatus.PENDING).currentFileKey("report/v1.pdf").reportCode("CLGXK/004")
                .createdBy("lap.bieu").build();
        when(instances.findById(51L)).thenReturn(Optional.of(instance));
        when(instances.save(any())).thenAnswer(i -> i.getArgument(0));
        when(configs.findById(7L)).thenReturn(Optional.of(ReportConfig.builder().code("CLGXK").name("Báo cáo CL")
                .flowableProcessKey("bc-cl-{orgLevel}").build()));
    }

    @Test
    void capDonViLap_quyTrinhTheoCap_roiApDungKetQuaLenBan() {
        ArgumentCaptor<ApprovalTarget> target = ArgumentCaptor.forClass(ApprovalTarget.class);
        when(engine.approveWithSignedFile(target.capture(), org.mockito.ArgumentMatchers.eq("REF"), org.mockito.ArgumentMatchers.eq("report/sim.pdf"),
                org.mockito.ArgumentMatchers.eq("tx-1"), org.mockito.ArgumentMatchers.eq("S1")))
                .thenReturn(new ApprovalOutcome(ApprovalOutcome.State.APPROVED, "report/sim.pdf", null, List.of()));

        ReportInstance saved = service.approveSimSigned(51L, "BUILDING", "REF", "report/sim.pdf", "tx-1", "S1");

        assertThat(target.getValue().getProcessKey()).isEqualTo("bc-cl-site");
        assertThat(target.getValue().getFileKey()).isEqualTo("report/v1.pdf");
        assertThat(saved.getApprovalStatus()).isEqualTo(ApprovalStatus.APPROVED);
        assertThat(saved.getCurrentFileKey()).isEqualTo("report/sim.pdf");
        verify(instances).save(instance);
    }

    @Test
    void khongCoCap_quyTrinhTheoCauHinhVaCapCuaDonVi() {
        when(instances.findWarehouseLevel(16L)).thenReturn("BRANCH");
        ArgumentCaptor<ApprovalTarget> target = ArgumentCaptor.forClass(ApprovalTarget.class);
        when(engine.approveWithSignedFile(target.capture(), any(), any(), any(), any()))
                .thenReturn(new ApprovalOutcome(ApprovalOutcome.State.PENDING, "report/sim.pdf", null, List.of()));

        ReportInstance saved = service.approveSimSigned(51L, null, "REF", "report/sim.pdf", "tx-1", null);

        assertThat(target.getValue().getProcessKey()).isEqualTo("bc-cl-branch");
        assertThat(saved.getApprovalStatus()).isEqualTo(ApprovalStatus.PENDING);
    }
}
