package com.fis.approval.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.model.AssignedTask;
import com.fis.approval.notify.SignRequestNotifier;
import com.fis.approval.resolve.ApproverResolver;
import com.fis.approval.sign.DocumentSignerRegistry;
import com.fis.approval.sign.SignResult;
import com.fis.approval.sim.SimSignContext;
import com.fis.approval.sim.SimSignEndpoint;
import com.fis.approval.sim.SimSignException;
import org.springframework.http.HttpStatus;
import com.fis.approval.store.SignatureRow;
import com.fis.approval.store.SignatureStore;
import com.fis.bpm.client.dto.StartResultDto;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.bpm.client.service.WorkflowStartService;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import jakarta.validation.ValidationException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.ObjectProvider;

/** Gửi duyệt (người lập ký luôn), chỉ người được giao mới ký/từ chối, Từ chối ghi dòng ký REJECTED. */
class ApprovalEngineTest {

    private final WorkflowStartService start = mock(WorkflowStartService.class);
    private final TaskFacadeService tasks = mock(TaskFacadeService.class);
    private final TaskAssigner assigner = mock(TaskAssigner.class);
    private final DocumentSignerRegistry signers = mock(DocumentSignerRegistry.class);
    private final SignatureStore store = mock(SignatureStore.class);
    private final SignRequestNotifier notifier = mock(SignRequestNotifier.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final SimSignEndpoint simEndpoint = mock(SimSignEndpoint.class);
    private final ApprovalEngine engine;

    private final ApprovalTarget target = ApprovalTarget.builder().ownerTable("REPORT_INSTANCE").ownerId(51L)
            .processKey("bc-cl-site").orgId(16L).initiator("thukho.nhakhoa2").fileKey("v0.pdf")
            .displayCode("CLGXK/004").notifyEvent("REPORT_SIGN_REQUEST").build();

    @SuppressWarnings("unchecked")
    ApprovalEngineTest() {
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        ObjectProvider<SignerDirectory> dir = mock(ObjectProvider.class);
        engine = new ApprovalEngine(start, tasks, mock(ApproverResolver.class), assigner, signers, store, notifier,
                dir, messages, simEndpoint);
    }

    private static TaskViewDto task(String id, String key, String assignee) {
        TaskViewDto t = new TaskViewDto();
        t.setTaskId(id);
        t.setTaskDefinitionKey(key);
        t.setName(key);
        t.setAssignee(assignee);
        return t;
    }

    @Test
    void guiDuyet_nguoiLapKyLuon_roiGiaoVaBaoBuocKe() {
        when(start.start(eq("bc-cl-site"), eq("REPORT_INSTANCE:51"), any())).thenReturn(new StartResultDto());
        AssignedTask lap = new AssignedTask("t1", "nguoiLap", "Người lập biểu", "thukho.nhakhoa2");
        AssignedTask tdk = new AssignedTask("t2", "truongDiemKho", "Trưởng điểm kho", "tdk.phucly");
        when(assigner.assignOpen(any())).thenReturn(List.of(lap)).thenReturn(List.of(tdk));
        when(signers.sign(any(), any())).thenReturn(SignResult.builder().objectKey("v1.pdf").build());
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51")).thenReturn(List.of(task("t2", "truongDiemKho", "tdk.phucly")));

        ApprovalOutcome out = engine.submit(target, Map.of());

        assertThat(out.state()).isEqualTo(ApprovalOutcome.State.PENDING);
        assertThat(out.fileKey()).isEqualTo("v1.pdf");
        verify(tasks).complete("t1", Map.of("approved", true));
        verify(notifier).signRequested(target, tdk, "thukho.nhakhoa2");
    }

    @Test
    void guiDuyetLoiSauKhiStart_thiKetThucInstance() {
        when(start.start(any(), any(), any())).thenReturn(new StartResultDto());
        when(assigner.assignOpen(any())).thenThrow(new ValidationException("approval.roleScopeEmpty"));

        assertThatThrownBy(() -> engine.submit(target, Map.of())).hasMessage("approval.roleScopeEmpty");
        verify(start).endByBusinessKey(eq("REPORT_INSTANCE:51"), anyString(), eq(null), eq(null));
    }

    @Test
    void nguoiKhongDuocGiao_khongKyKhongTuChoiDuoc() {
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t2", "truongDiemKho", "tdk.phucly")));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("thukho.nhakhoa2");
            assertThatThrownBy(() -> engine.approve(target)).hasMessage("approval.task.notAssignee");
            assertThatThrownBy(() -> engine.reject(target, "sai số")).hasMessage("approval.task.notAssignee");
        }
        verify(tasks, never()).complete(anyString(), any());
        verify(signers, never()).sign(any(), any());
    }

    @Test
    void tuChoi_ghiDongKyRejectedKemLyDo_khongGoiKySo() {
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t9", "x", "lanhdao"), task("t2", "truongDiemKho", "TDK.PhucLy")));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("tdk.phucly");
            ApprovalOutcome out = engine.reject(target, " sai số liệu ");
            assertThat(out.state()).isEqualTo(ApprovalOutcome.State.REJECTED);
        }
        ArgumentCaptor<SignatureRow> row = ArgumentCaptor.forClass(SignatureRow.class);
        verify(store).saveSignature(eq("REPORT_INSTANCE"), eq(51L), row.capture(), eq("tdk.phucly"));
        assertThat(row.getValue().getSignResult()).isEqualTo(SignatureRow.RESULT_REJECTED);
        assertThat(row.getValue().getRejectReason()).isEqualTo("sai số liệu");
        assertThat(row.getValue().getSignRole()).isEqualTo("truongDiemKho");
        verify(tasks).complete("t2", Map.of("approved", false, "rejectReason", "sai số liệu"));
        verify(signers, never()).sign(any(), any());
    }

    @Test
    void tuChoi_baoNguoiLapKemLyDo() {
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t2", "truongDiemKho", "tdk.phucly")));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("tdk.phucly");
            engine.reject(target, " sai số liệu ");
        }
        verify(notifier).rejected(target, "truongDiemKho", "truongDiemKho", "tdk.phucly", "sai số liệu");
    }

    @Test
    void kyBuocGiua_baoNguoiLapKyXongBuoc_khongBaoDuyetXong() {
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t2", "truongDiemKho", "tdk.phucly")))
                .thenReturn(List.of(task("t3", "lanhDao", "ld.cuc")));
        when(signers.sign(any(), any())).thenReturn(SignResult.builder().objectKey("v2.pdf").build());
        when(assigner.assignOpen(any())).thenReturn(List.of(new AssignedTask("t3", "lanhDao", "Lãnh đạo", "ld.cuc")));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("tdk.phucly");
            assertThat(engine.approve(target).state()).isEqualTo(ApprovalOutcome.State.PENDING);
        }
        verify(notifier).stepSigned(target, "truongDiemKho", "truongDiemKho", "tdk.phucly");
        verify(notifier, never()).approved(any(), any(), any());
    }

    @Test
    void kyBuocCuoi_chiBaoDuyetXong() {
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t3", "lanhDao", "ld.cuc")))
                .thenReturn(List.of());
        when(signers.sign(any(), any())).thenReturn(SignResult.builder().objectKey("v3.pdf").build());
        when(assigner.assignOpen(any())).thenReturn(List.of());
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("ld.cuc");
            assertThat(engine.approve(target).state()).isEqualTo(ApprovalOutcome.State.APPROVED);
        }
        verify(notifier).approved(target, "lanhDao", "ld.cuc");
        verify(notifier, never()).stepSigned(any(), any(), any(), any());
    }

    @Test
    void tuChoiThieuLyDo_thiChan() {
        assertThatThrownBy(() -> engine.reject(target, "  ")).hasMessage("approval.reject.reasonRequired");
    }

    @Test
    void kyXongNhungGiaoBuocKeLoi_vanBaoKyXongBuoc_dungMotLan_khongBaoDuyetXong() {
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t2", "truongDiemKho", "tdk.phucly")));
        when(signers.sign(any(), any())).thenReturn(SignResult.builder().objectKey("v2.pdf").build());
        when(assigner.assignOpen(any())).thenThrow(new ValidationException("approval.roleScopeEmpty"));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("tdk.phucly");
            assertThat(engine.approve(target).state()).isEqualTo(ApprovalOutcome.State.PENDING);
        }
        verify(notifier, times(1)).stepSigned(target, "truongDiemKho", "truongDiemKho", "tdk.phucly");
        verify(notifier, never()).approved(any(), any(), any());
    }

    @Test
    void kySimBat_duongPheDuyetCu_biChan409_khongKyKhongHoanThanhBuoc() {
        when(simEndpoint.enabled()).thenReturn(true);

        assertThatThrownBy(() -> engine.approve(target)).isInstanceOf(SimSignException.class)
                .extracting(e -> ((SimSignException) e).status()).isEqualTo(HttpStatus.CONFLICT);
        verify(signers, never()).sign(any(), any());
        verify(tasks, never()).complete(anyString(), any());
    }

    @Test
    void approveWithSignedFile_ghiDongKyCoExtRef_hoanThanhBuoc_giuFileDaKy_khongGoiKySo() {
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t3", "lanhDao", "ld.cuc")))
                .thenReturn(List.of());
        when(assigner.assignOpen(any())).thenReturn(List.of());
        ApprovalOutcome out;
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("ld.cuc");
            out = engine.approveWithSignedFile(target, SimSignContext.sourceRefOf(target, "lanhDao"), "signed/sim-1.pdf",
                    "tx-uuid-1", "SERIAL-9");
        }
        assertThat(out.state()).isEqualTo(ApprovalOutcome.State.APPROVED);
        assertThat(out.fileKey()).isEqualTo("signed/sim-1.pdf");
        ArgumentCaptor<SignatureRow> row = ArgumentCaptor.forClass(SignatureRow.class);
        verify(store).saveSignature(eq("REPORT_INSTANCE"), eq(51L), row.capture(), eq("ld.cuc"));
        assertThat(row.getValue().getSignResult()).isEqualTo(SignatureRow.RESULT_SIGNED);
        assertThat(row.getValue().getSignRole()).isEqualTo("lanhDao");
        assertThat(row.getValue().getExtRef()).isEqualTo("tx-uuid-1");
        assertThat(row.getValue().getCertType()).isEqualTo(SignatureRow.CERT_SIM);
        assertThat(row.getValue().getCertificateNo()).isEqualTo("SERIAL-9");
        verify(tasks).complete("t3", Map.of("approved", true));
        verify(signers, never()).sign(any(), any());
        verify(notifier).approved(target, "lanhDao", "ld.cuc");
        // đường ký mới không bị chặn bởi cờ SIM (chính nó là đường SIM)
        verify(simEndpoint, never()).enabled();
        // taskId của bước vừa kiểm được dùng luôn: chỉ 2 lần hỏi bpm (kiểm bước + "còn bước nào mở không"), không tra lại
        verify(tasks, times(2)).activeTasksByBusinessKey("REPORT_INSTANCE:51");
    }

    @Test
    void approveWithSignedFile_vanBanDoiFile_409DocumentChanged_khongGhiGi() {
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t3", "lanhDao", "ld.cuc")));
        // giao dịch được cấp khi file còn là v0.pdf; nay văn bản đã sang file khác (bước khác ký xong)
        String oldRef = SimSignContext.sourceRefOf(target, "lanhDao");
        ApprovalTarget moved = target.toBuilder().fileKey("v1-signed.pdf").build();
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("ld.cuc");
            assertThatThrownBy(() -> engine.approveWithSignedFile(moved, oldRef, "signed/x.pdf", "tx", null))
                    .isInstanceOf(SimSignException.class)
                    .satisfies(e -> {
                        assertThat(((SimSignException) e).status()).isEqualTo(HttpStatus.CONFLICT);
                        assertThat(((SimSignException) e).code()).isEqualTo("SIM_DOCUMENT_CHANGED");
                    });
        }
        verify(store, never()).saveSignature(anyString(), any(), any(), anyString());
        verify(tasks, never()).complete(anyString(), any());
    }

    @Test
    void approveWithSignedFile_buocDaChuyenSangBuocKhac_409DocumentChanged() {
        // giao dịch cấp cho bước lanhDao; nay người gọi đang giữ bước khác (cùng người ký 2 bước liền nhau)
        String refOfLanhDao = SimSignContext.sourceRefOf(target, "lanhDao");
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t4", "kiemSoat", "ld.cuc")));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("ld.cuc");
            assertThatThrownBy(() -> engine.approveWithSignedFile(target, refOfLanhDao, "signed/x.pdf", "tx", null))
                    .isInstanceOf(SimSignException.class)
                    .extracting(e -> ((SimSignException) e).code()).isEqualTo("SIM_DOCUMENT_CHANGED");
        }
        verify(tasks, never()).complete(anyString(), any());
    }

    @Test
    void approveWithSignedFile_nguoiKhongDuocGiao_khongGhiGi() {
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t2", "truongDiemKho", "tdk.phucly")));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("thukho.nhakhoa2");
            assertThatThrownBy(() -> engine.approveWithSignedFile(target, "ref", "x.pdf", "tx", null))
                    .hasMessage("approval.sim.notAssignee");
        }
        verify(store, never()).saveSignature(anyString(), any(), any(), anyString());
        verify(tasks, never()).complete(anyString(), any());
    }

    @Test
    void currentStep_nguoiDuocGiao_traBuoc_nguoiKhac403_khongCoBuoc409() {
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t2", "truongDiemKho", "TDK.PhucLy")))
                .thenReturn(List.of(task("t2", "truongDiemKho", "TDK.PhucLy")))
                .thenReturn(List.of());
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("tdk.phucly");
            ApprovalEngine.Step step = engine.currentStep(target);
            assertThat(step.stepKey()).isEqualTo("truongDiemKho");
            assertThat(step.taskId()).isEqualTo("t2");

            core.when(CoreUtils::getUsername).thenReturn("nguoi.khac");
            assertThatThrownBy(() -> engine.currentStep(target)).isInstanceOf(SimSignException.class)
                    .satisfies(e -> {
                        SimSignException ex = (SimSignException) e;
                        assertThat(ex.status()).isEqualTo(HttpStatus.FORBIDDEN);
                        // không lộ tên bước / người được giao
                        assertThat(ex.messageKey()).isEqualTo("approval.sim.notAssignee");
                        assertThat(ex.args()).isEmpty();
                    });

            assertThatThrownBy(() -> engine.currentStep(target)).isInstanceOf(SimSignException.class)
                    .extracting(e -> ((SimSignException) e).status()).isEqualTo(HttpStatus.CONFLICT);
        }
    }

    // ------------------------------------------------------------------ M1: SIM bật ⇒ Gửi duyệt không tự ký bằng SIGN_PDF cũ

    @Test
    void guiDuyet_simBat_buocCuaNguoiGuiKhongTuKy_vaoDanhSachMo_khongGoiKySo() {
        when(simEndpoint.enabled()).thenReturn(true);
        when(start.start(eq("bc-cl-site"), eq("REPORT_INSTANCE:51"), any())).thenReturn(new StartResultDto());
        AssignedTask lap = new AssignedTask("t1", "nguoiLap", "Người lập biểu", "thukho.nhakhoa2");
        when(assigner.assignOpen(any())).thenReturn(List.of(lap));
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t1", "nguoiLap", "thukho.nhakhoa2")));

        ApprovalOutcome out = engine.submit(target, Map.of());

        assertThat(out.state()).isEqualTo(ApprovalOutcome.State.PENDING);
        assertThat(out.fileKey()).isEqualTo("v0.pdf");
        verify(signers, never()).sign(any(), any());
        verify(tasks, never()).complete(anyString(), any());
        verify(store, never()).saveSignature(anyString(), any(), any(), anyString());
        verify(assigner, times(1)).assignOpen(any());
    }

    @Test
    void guiDuyet_simBat_khongPhuThuocApiKySo_kyThatBaiKhongBiGoi() {
        when(simEndpoint.enabled()).thenReturn(true);
        when(start.start(any(), any(), any())).thenReturn(new StartResultDto());
        when(assigner.assignOpen(any())).thenReturn(List.of(
                new AssignedTask("t1", "nguoiLap", "Người lập biểu", "thukho.nhakhoa2")));
        when(signers.sign(any(), any())).thenThrow(new IllegalStateException("SIGN_PDF inactive"));
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t1", "nguoiLap", "thukho.nhakhoa2")));

        assertThat(engine.submit(target, Map.of()).state()).isEqualTo(ApprovalOutcome.State.PENDING);
        verify(start, never()).endByBusinessKey(anyString(), anyString(), any(), any());
    }

    // ------------------------------------------------------------------ policy THEO LẦN GỌI (phase 5): đè công tắc toàn hệ thống

    private void guiDuyetMotBuoc() {
        when(start.start(any(), any(), any())).thenReturn(new StartResultDto());
        when(assigner.assignOpen(any())).thenReturn(List.of(
                new AssignedTask("t1", "nguoiLap", "Người lập biểu", "thukho.nhakhoa2"))).thenReturn(List.of());
        when(signers.sign(any(), any())).thenReturn(SignResult.builder().objectKey("v1.pdf").build());
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51")).thenReturn(List.of());
    }

    @Test
    void guiDuyet_policyRemote_tuKyDuSimToanHeThongBat_ghiCertTypeRemote() {
        when(simEndpoint.enabled()).thenReturn(true);
        guiDuyetMotBuoc();

        ApprovalOutcome out = engine.submit(target, Map.of(), new ApprovalMethodPolicy(false, null, SignatureRow.CERT_REMOTE));

        assertThat(out.state()).isEqualTo(ApprovalOutcome.State.APPROVED);
        verify(tasks).complete("t1", Map.of("approved", true));
        ArgumentCaptor<SignatureRow> row = ArgumentCaptor.forClass(SignatureRow.class);
        verify(store).saveSignature(eq("REPORT_INSTANCE"), eq(51L), row.capture(), eq("thukho.nhakhoa2"));
        assertThat(row.getValue().getCertType()).isEqualTo("REMOTE");
    }

    @Test
    void guiDuyet_certTypeDoMayChuChon_khongTinGiaTriBenKyTraVe() {
        when(simEndpoint.enabled()).thenReturn(false);
        guiDuyetMotBuoc();
        when(signers.sign(any(), any())).thenReturn(
                SignResult.builder().objectKey("v1.pdf").certType("SIM").build());

        // submit không truyền policy (đường mặc định/global) — signer tự khai "SIM" nhưng đường thực tế là máy chủ ký.
        engine.submit(target, Map.of());

        ArgumentCaptor<SignatureRow> row = ArgumentCaptor.forClass(SignatureRow.class);
        verify(store).saveSignature(eq("REPORT_INSTANCE"), eq(51L), row.capture(), eq("thukho.nhakhoa2"));
        assertThat(row.getValue().getCertType()).isEqualTo("REMOTE");
    }

    @Test
    void policyKhongKhaiCertType_macDinhRemote() {
        assertThat(new ApprovalMethodPolicy(false, null, null).remoteCertType()).isEqualTo("REMOTE");
        assertThat(ApprovalMethodPolicy.global(false).remoteCertType()).isEqualTo("REMOTE");
        assertThat(ApprovalMethodPolicy.global(true).deferSubmitSigning()).isTrue();
        assertThat(ApprovalMethodPolicy.global(false).legacyApproveRefusal()).isNull();
    }

    @Test
    void guiDuyet_policySim_hoanKyDuSimToanHeThongTat() {
        when(simEndpoint.enabled()).thenReturn(false);
        when(start.start(any(), any(), any())).thenReturn(new StartResultDto());
        when(assigner.assignOpen(any())).thenReturn(List.of(
                new AssignedTask("t1", "nguoiLap", "Người lập biểu", "thukho.nhakhoa2")));
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t1", "nguoiLap", "thukho.nhakhoa2")));

        assertThat(engine.submit(target, Map.of(), new ApprovalMethodPolicy(true, null, null)).state())
                .isEqualTo(ApprovalOutcome.State.PENDING);
        verify(signers, never()).sign(any(), any());
        verify(tasks, never()).complete(anyString(), any());
    }

    @Test
    void pheDuyet_policyChoPhep_kyDuSimToanHeThongBat() {
        when(simEndpoint.enabled()).thenReturn(true);
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t2", "truongDiemKho", "tdk.phucly")));
        when(signers.sign(any(), any())).thenReturn(SignResult.builder().objectKey("v2.pdf").build());
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("tdk.phucly");
            assertThat(engine.approve(target, new ApprovalMethodPolicy(false, null, SignatureRow.CERT_REMOTE)).state())
                    .isEqualTo(ApprovalOutcome.State.PENDING);
        }
        ArgumentCaptor<SignatureRow> row = ArgumentCaptor.forClass(SignatureRow.class);
        verify(store).saveSignature(eq("REPORT_INSTANCE"), eq(51L), row.capture(), eq("tdk.phucly"));
        assertThat(row.getValue().getCertType()).isEqualTo("REMOTE");
    }

    @Test
    void pheDuyet_policyTuChoi_400_khongKy() {
        assertThatThrownBy(() -> engine.approve(target,
                new ApprovalMethodPolicy(false, ApprovalMethodPolicy.methodNotAllowed(), null)))
                .isInstanceOfSatisfying(SimSignException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.code()).isEqualTo("APPROVAL_METHOD_NOT_ALLOWED");
                });
        verify(signers, never()).sign(any(), any());
    }

    @Test
    void guiDuyet_simTat_nguoiGuiVanTuKyNhuCu() {
        when(simEndpoint.enabled()).thenReturn(false);
        when(start.start(any(), any(), any())).thenReturn(new StartResultDto());
        AssignedTask lap = new AssignedTask("t1", "nguoiLap", "Người lập biểu", "thukho.nhakhoa2");
        when(assigner.assignOpen(any())).thenReturn(List.of(lap)).thenReturn(List.of());
        when(signers.sign(any(), any())).thenReturn(SignResult.builder().objectKey("v1.pdf").build());
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51")).thenReturn(List.of());

        ApprovalOutcome out = engine.submit(target, Map.of());

        assertThat(out.state()).isEqualTo(ApprovalOutcome.State.APPROVED);
        verify(tasks).complete("t1", Map.of("approved", true));
    }

    @Test
    void simSignRequired_chiTrueKhiSimBatVaNguoiGoiCoBuocMo() {
        when(tasks.activeTasksByBusinessKey("REPORT_INSTANCE:51"))
                .thenReturn(List.of(task("t1", "nguoiLap", "Thukho.NhaKhoa2")));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("thukho.nhakhoa2");

            when(simEndpoint.enabled()).thenReturn(false);
            assertThat(engine.simSignRequired(target)).isFalse();

            when(simEndpoint.enabled()).thenReturn(true);
            assertThat(engine.simSignRequired(target)).isTrue();

            core.when(CoreUtils::getUsername).thenReturn("nguoi.khac");
            assertThat(engine.simSignRequired(target)).isFalse();
        }
    }

    @Test
    void simSignRequired_bpmLoi_traFalse_khongNem() {
        when(simEndpoint.enabled()).thenReturn(true);
        when(tasks.activeTasksByBusinessKey(anyString())).thenThrow(new IllegalStateException("bpm down"));

        assertThat(engine.simSignRequired(target)).isFalse();
    }
}
