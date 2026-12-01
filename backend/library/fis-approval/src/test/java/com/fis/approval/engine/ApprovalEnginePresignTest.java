package com.fis.approval.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.model.AssignedTask;
import com.fis.approval.notify.SignRequestNotifier;
import com.fis.approval.resolve.ApproverResolver;
import com.fis.approval.resolve.InitiatorStepFinder;
import com.fis.approval.sign.DocumentSignerRegistry;
import com.fis.approval.sign.SignRequest;
import com.fis.approval.sign.SignResult;
import com.fis.approval.sim.SimSignContext;
import com.fis.approval.sim.SimSignEndpoint;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.store.SignatureRow;
import com.fis.approval.store.SignatureStore;
import com.fis.bpm.client.dto.StartResultDto;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.bpm.client.service.WorkflowStartService;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Người lập ký trước chân chưa tới lượt (md QLCL Tổng quan §4, BA chốt L01) — BBKTDK: Thủ kho → KTV → Trưởng/Phó trưởng
 * điểm kho, người lập tdk.a là Trưởng điểm kho.
 */
class ApprovalEnginePresignTest {

    private static final String BK = "DOC_HEADER:3781";

    private final WorkflowStartService start = mock(WorkflowStartService.class);
    private final TaskFacadeService tasks = mock(TaskFacadeService.class);
    private final TaskAssigner assigner = mock(TaskAssigner.class);
    private final DocumentSignerRegistry signers = mock(DocumentSignerRegistry.class);
    private final SignatureStore store = mock(SignatureStore.class);
    private final SignRequestNotifier notifier = mock(SignRequestNotifier.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final InitiatorPresign presign = mock(InitiatorPresign.class);
    private final ApprovalEngine engine;

    private final ApprovalTarget target = ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(3781L)
            .processKey("QLCL_X").initiator("tdk.a").owner("tdk.a").fileKey("v0.pdf").displayCode("BBKTDK-0105")
            .initiatorPresign(true).build();
    private final InitiatorStepFinder.Step tdk = new InitiatorStepFinder.Step("tdk", "TRƯỞNG/PHÓ TRƯỞNG ĐIỂM KHO");
    private final AssignedTask thuKho = new AssignedTask("t1", "thuKho", "THỦ KHO", "thukho.a");

    @SuppressWarnings("unchecked")
    ApprovalEnginePresignTest() {
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        engine = new ApprovalEngine(start, tasks, mock(ApproverResolver.class), assigner, signers, store, notifier,
                mock(ObjectProvider.class), messages, mock(SimSignEndpoint.class));
        engine.setPresign(presign);
    }

    private static TaskViewDto open(String id, String key, String assignee) {
        TaskViewDto t = new TaskViewDto();
        t.setTaskId(id);
        t.setTaskDefinitionKey(key);
        t.setName(key);
        t.setAssignee(assignee);
        return t;
    }

    @Test
    void guiDuyet_nguoiLapKhongPhaiChanDau_kyLuonChanCuaMinh_khongHoanTatBuocNao_baoChanDau() {
        when(start.start(eq("QLCL_X"), eq(BK), any())).thenReturn(new StartResultDto());
        when(assigner.assignOpen(any())).thenReturn(List.of(thuKho));
        List<TaskViewDto> openTasks = List.of(open("t1", "thuKho", "thukho.a"));
        when(tasks.activeTasksByBusinessKey(BK)).thenReturn(openTasks);
        when(presign.pending(any(), eq("tdk.a"), eq(openTasks))).thenReturn(tdk);
        when(signers.sign(any(), any())).thenReturn(SignResult.builder().objectKey("v1.pdf").build());

        ApprovalOutcome out = engine.submit(target, Map.of());

        assertThat(out.state()).isEqualTo(ApprovalOutcome.State.PENDING);
        assertThat(out.fileKey()).isEqualTo("v1.pdf");
        ArgumentCaptor<SignRequest> req = ArgumentCaptor.forClass(SignRequest.class);
        verify(signers).sign(any(), req.capture());
        assertThat(req.getValue().getAnchorText()).isEqualTo("TRƯỞNG/PHÓ TRƯỞNG ĐIỂM KHO");
        assertThat(req.getValue().getObjectKey()).isEqualTo("v0.pdf");
        ArgumentCaptor<SignatureRow> row = ArgumentCaptor.forClass(SignatureRow.class);
        verify(store).saveSignature(eq("DOC_HEADER"), eq(3781L), row.capture(), eq("tdk.a"));
        assertThat(row.getValue().getSignRole()).isEqualTo("tdk");
        assertThat(row.getValue().getSignResult()).isEqualTo(SignatureRow.RESULT_SIGNED);
        verify(tasks, never()).complete(anyString(), any());
        verify(presign).mark(openTasks, "tdk", "tdk.a");
        verify(notifier).signRequested(any(), eq(thuKho), eq("tdk.a"));
    }

    @Test
    void guiDuyet_nguoiGuiKhongPhaiNguoiLapHoSo_khongKyTruoc() {
        when(start.start(any(), any(), any())).thenReturn(new StartResultDto());
        when(assigner.assignOpen(any())).thenReturn(List.of(thuKho));
        when(tasks.activeTasksByBusinessKey(BK)).thenReturn(List.of(open("t1", "thuKho", "thukho.a")));

        engine.submit(target.toBuilder().owner("admin_dtnn").build(), Map.of());
        engine.submit(target.toBuilder().owner(null).build(), Map.of());

        verify(presign, never()).pending(any(), anyString(), any());
        verify(signers, never()).sign(any(), any());
    }

    @Test
    void guiDuyet_traChanLoi_vanGuiDuoc_kyKhiToiLuot() {
        when(start.start(any(), any(), any())).thenReturn(new StartResultDto());
        when(assigner.assignOpen(any())).thenReturn(List.of(thuKho));
        when(tasks.activeTasksByBusinessKey(BK)).thenReturn(List.of(open("t1", "thuKho", "thukho.a")));
        when(presign.pending(any(), anyString(), any())).thenThrow(new IllegalStateException("db"));

        assertThat(engine.submit(target, Map.of()).state()).isEqualTo(ApprovalOutcome.State.PENDING);
        verify(start, never()).endByBusinessKey(anyString(), anyString(), any(), any());
        verify(signers, never()).sign(any(), any());
    }

    @Test
    void giaoLaiBuocKet_cungBoQuaChanDaKyTruoc() {
        AssignedTask tdkTask = new AssignedTask("t3", "tdk", "TDK", "tdk.a");
        AssignedTask next = new AssignedTask("t4", "cct", "CCT", "cct.a");
        when(assigner.assignOpen(any())).thenReturn(List.of(tdkTask)).thenReturn(List.of(next));
        when(tasks.activeTasksByBusinessKey(BK)).thenReturn(List.of(open("t3", "tdk", "tdk.a")));
        when(presign.presigned(any(), eq(List.of(tdkTask)), any())).thenReturn(List.of(tdkTask));

        List<AssignedTask> out;
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("admin");
            out = engine.assignStalled(target);
        }

        assertThat(out).containsExactly(next);
        verify(tasks).complete("t3", Map.of("approved", true));
        verify(notifier).signRequested(target, next, "admin");
    }

    @Test
    void quyTrinhQuayLaiBuocCu_moiKhoaBuocChiTuHoanTatMotLan() {
        AssignedTask lan1 = new AssignedTask("t3", "tdk", "TDK", "tdk.a");
        AssignedTask lan2 = new AssignedTask("t5", "tdk", "TDK", "tdk.a");
        when(assigner.assignOpen(any())).thenReturn(List.of(lan1)).thenReturn(List.of(lan2));
        when(tasks.activeTasksByBusinessKey(BK)).thenReturn(List.of(open("t3", "tdk", "tdk.a")));
        when(presign.presigned(any(), any(), any())).thenAnswer(i -> i.getArgument(1));

        List<AssignedTask> out;
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("admin");
            out = engine.assignStalled(target);
        }

        assertThat(out).containsExactly(lan2);
        verify(tasks).complete("t3", Map.of("approved", true));
        verify(tasks, never()).complete(eq("t5"), any());
    }

    @Test
    void guiDuyet_tatCo_khongKyTruoc() {
        when(start.start(any(), any(), any())).thenReturn(new StartResultDto());
        when(assigner.assignOpen(any())).thenReturn(List.of(thuKho));
        when(tasks.activeTasksByBusinessKey(BK)).thenReturn(List.of(open("t1", "thuKho", "thukho.a")));

        engine.submit(target.toBuilder().initiatorPresign(false).build(), Map.of());

        verify(presign, never()).pending(any(), anyString(), any());
        verify(signers, never()).sign(any(), any());
    }

    @Test
    void guiDuyetSim_khongKyLucGui_choKySimNgaySau() {
        when(start.start(any(), any(), any())).thenReturn(new StartResultDto());
        when(assigner.assignOpen(any())).thenReturn(List.of(thuKho));
        when(tasks.activeTasksByBusinessKey(BK)).thenReturn(List.of(open("t1", "thuKho", "thukho.a")));

        engine.submit(target, Map.of(), new ApprovalMethodPolicy(true, null, SignatureRow.CERT_SIM));

        verify(presign, never()).pending(any(), anyString(), any());
        verify(store, never()).saveSignature(any(), any(), any(), any());
    }

    @Test
    void pheDuyetChanGiua_toiLuotChanDaKyTruoc_hoanTatLuon_duyetXong() {
        AssignedTask tdkTask = new AssignedTask("t3", "tdk", "TRƯỞNG/PHÓ TRƯỞNG ĐIỂM KHO", "tdk.a");
        when(tasks.activeTasksByBusinessKey(BK)).thenReturn(List.of(open("t2", "ktv", "ktv.1")))
                .thenReturn(List.of(open("t3", "tdk", "tdk.a")))
                .thenReturn(List.of());
        when(assigner.assignOpen(any())).thenReturn(List.of(tdkTask)).thenReturn(List.of());
        when(presign.presigned(any(), eq(List.of(tdkTask)), any())).thenReturn(List.of(tdkTask));
        when(signers.sign(any(), any())).thenReturn(SignResult.builder().objectKey("v3.pdf").build());

        ApprovalOutcome out;
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("ktv.1");
            out = engine.approve(target, new ApprovalMethodPolicy(false, null, SignatureRow.CERT_REMOTE));
        }

        assertThat(out.state()).isEqualTo(ApprovalOutcome.State.APPROVED);
        verify(tasks).complete("t2", Map.of("approved", true));
        verify(tasks).complete("t3", Map.of("approved", true));
        verify(notifier, never()).signRequested(any(), eq(tdkTask), anyString());
        verify(notifier).approved(any(), eq("ktv"), eq("ktv.1"));
    }

    @Test
    void sim_currentStep_nguoiLapChuaToiLuot_traChanKyTruoc_nguoiKhac403() {
        List<TaskViewDto> openTasks = List.of(open("t1", "thuKho", "thukho.a"));
        when(tasks.activeTasksByBusinessKey(BK)).thenReturn(openTasks);
        when(presign.pending(any(), eq("tdk.a"), eq(openTasks))).thenReturn(tdk);
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("tdk.a");
            assertThat(engine.currentStep(target))
                    .isEqualTo(new ApprovalEngine.Step(null, "tdk", "TRƯỞNG/PHÓ TRƯỞNG ĐIỂM KHO"));
            assertThat(engine.simSignRequired(target)).isFalse(); // SIM tắt

            // Người được giao chân sau nhưng không phải người lập ⇒ không ký trước lượt.
            core.when(CoreUtils::getUsername).thenReturn("ktv.1");
            assertThatThrownBy(() -> engine.currentStep(target)).isInstanceOf(SimSignException.class);
        }
        verify(presign, never()).pending(any(), eq("ktv.1"), any());
    }

    @Test
    void sim_luuBanKyChanKyTruoc_chiGhiDongKy_khongHoanTatBuoc() {
        List<TaskViewDto> openTasks = List.of(open("t1", "thuKho", "thukho.a"));
        when(tasks.activeTasksByBusinessKey(BK)).thenReturn(openTasks);
        when(presign.pending(any(), eq("tdk.a"), eq(openTasks))).thenReturn(tdk);

        ApprovalOutcome out;
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("tdk.a");
            out = engine.approveWithSignedFile(target, SimSignContext.sourceRefOf(target, "tdk"), "signed/sim-9.pdf",
                    "tx-9", "SER");
        }

        assertThat(out.state()).isEqualTo(ApprovalOutcome.State.PENDING);
        assertThat(out.fileKey()).isEqualTo("signed/sim-9.pdf");
        ArgumentCaptor<SignatureRow> row = ArgumentCaptor.forClass(SignatureRow.class);
        verify(store).saveSignature(eq("DOC_HEADER"), eq(3781L), row.capture(), eq("tdk.a"));
        assertThat(row.getValue().getSignRole()).isEqualTo("tdk");
        assertThat(row.getValue().getExtRef()).isEqualTo("tx-9");
        assertThat(row.getValue().getCertType()).isEqualTo(SignatureRow.CERT_SIM);
        verify(presign).mark(openTasks, "tdk", "tdk.a");
        verify(tasks, never()).complete(anyString(), any());
        verify(notifier, never()).stepSigned(any(), any(), any(), any());
    }

    @Test
    void sim_luuBanKyChanKyTruoc_sourceRefCuaChanKhac_409() {
        List<TaskViewDto> openTasks = List.of(open("t1", "thuKho", "thukho.a"));
        when(tasks.activeTasksByBusinessKey(BK)).thenReturn(openTasks);
        when(presign.pending(any(), eq("tdk.a"), eq(openTasks))).thenReturn(tdk);
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("tdk.a");
            String sourceRef = SimSignContext.sourceRefOf(target, "thuKho");
            assertThatThrownBy(() -> engine.approveWithSignedFile(target, sourceRef, "signed/x.pdf", "tx", null))
                    .isInstanceOf(SimSignException.class);
        }
        verify(store, never()).saveSignature(any(), any(), any(), any());
    }
}
