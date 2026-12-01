package com.fis.configengine.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.engine.ApprovalMethodPolicy;
import com.fis.approval.sign.SignApiClient;
import com.fis.approval.sim.SimSignEndpoint;
import com.fis.approval.sim.SimSignException;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.DocTypePolicyService.ApprovalMethodConfig;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Hình thức ký/duyệt theo chứng từ: cấu hình ∩ khả dụng, mặc định, QLVB, kiểm lúc Gửi duyệt / Phê duyệt. */
class DocApprovalMethodServiceTest {

    private final DocTypePolicyService policies = mock(DocTypePolicyService.class);
    private final DocTypeConfigService configs = mock(DocTypeConfigService.class);
    private final DocHeaderRepository repo = mock(DocHeaderRepository.class);
    private final SimSignEndpoint sim = mock(SimSignEndpoint.class);
    private final SignApiClient signApi = mock(SignApiClient.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final DocWorkflowSupport workflow = mock(DocWorkflowSupport.class);
    private final DocApprovalMethodService service =
            new DocApprovalMethodService(policies, configs, repo, sim, signApi, messages, workflow);
    private final DocHeader doc = DocHeader.builder().docHeaderId(7L).docTypeCode("BBKN").direction("IMPORT").build();

    private void config(ApprovalMethodConfig config, boolean simOn, boolean remoteOn) {
        when(configs.fetch("BBKN")).thenReturn(new DocTypeConfigDto());
        when(policies.approvalMethodConfig(any(DocTypeConfigDto.class), any())).thenReturn(config);
        when(sim.enabled()).thenReturn(simOn);
        when(signApi.isConfigured()).thenReturn(remoteOn);
    }

    private static ApprovalMethodConfig of(String def, String... methods) {
        return new ApprovalMethodConfig(List.of(methods), def);
    }

    private static void assertNotAllowed(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(SimSignException.class, e -> {
            assertThat(e.status()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.code()).isEqualTo("APPROVAL_METHOD_NOT_ALLOWED");
        });
    }

    @Test
    void chuaKhaiBao_simBat_laSimCongExternal() {
        config(ApprovalMethodConfig.UNSET, true, true);

        var m = service.resolve("BBKN", null);

        assertThat(m.submitModes()).containsExactly("INTERNAL", "EXTERNAL");
        assertThat(m.signMethods()).containsExactly("SIM");
        assertThat(m.defaultSignMethod()).isEqualTo("SIM");
    }

    @Test
    void chuaKhaiBao_simTat_laRemoteDuSignPdfChuaCauHinh() {
        config(ApprovalMethodConfig.UNSET, false, false);

        var m = service.resolve("BBKN", null);

        assertThat(m.signMethods()).containsExactly("REMOTE");
        assertThat(m.defaultSignMethod()).isEqualTo("REMOTE");
        assertThat(m.submitModes()).containsExactly("INTERNAL", "EXTERNAL");
    }

    @Test
    void daKhaiBao_giaoVoiKhaDung_giuThuTuCauHinh_usbLuonBiLoc() {
        config(of("REMOTE", "REMOTE", "USB", "SIM", "EXTERNAL"), true, true);

        var m = service.resolve("BBKN", null);

        assertThat(m.signMethods()).containsExactly("REMOTE", "SIM");
        assertThat(m.defaultSignMethod()).isEqualTo("REMOTE");
        assertThat(m.submitModes()).containsExactly("INTERNAL", "EXTERNAL");
    }

    @Test
    void hinhThucKhongKhaDung_biLoc_macDinhRoiVaoPhanTuDau() {
        config(of("SIM", "SIM", "REMOTE"), false, true);

        var m = service.resolve("BBKN", null);

        assertThat(m.signMethods()).containsExactly("REMOTE");
        assertThat(m.defaultSignMethod()).isEqualTo("REMOTE");
        assertThat(m.submitModes()).containsExactly("INTERNAL");
    }

    @Test
    void chiExternal_khongCoSubmitModeInternal_khongCoMacDinh() {
        config(of(null, "EXTERNAL"), true, true);

        var m = service.resolve("BBKN", null);

        assertThat(m.submitModes()).containsExactly("EXTERNAL");
        assertThat(m.signMethods()).isEmpty();
        assertThat(m.defaultSignMethod()).isNull();
    }

    @Test
    void chiUsb_khongConHinhThucNaoKhaDung() {
        config(of("USB", "USB"), true, true);

        var m = service.resolve("BBKN", null);

        assertThat(m.submitModes()).isEmpty();
        assertThat(m.signMethods()).isEmpty();
    }

    @Test
    void qlvb_chiMinhNoBoQuaMoiLuaChon() {
        DocTypeConfigDto cfg = new DocTypeConfigDto();
        cfg.setExtSignEndpoint("QLVB");
        when(configs.fetch("BBKN")).thenReturn(cfg);

        var m = service.resolve("BBKN", null);

        // hanx 27/10: EXTERNAL (duyệt ngoài + upload) luôn là đường dự phòng; EXT_SYSTEM đứng đầu = mặc định
        assertThat(m.submitModes()).containsExactly("EXT_SYSTEM", "EXTERNAL");
        assertThat(m.signMethods()).isEmpty();
        assertThat(m.defaultSignMethod()).isNull();
    }

    @Test
    void qlvb_khaiApprovalMethodsKhongCoExternal_vanTraExternalDuPhong() {
        DocTypeConfigDto cfg = new DocTypeConfigDto();
        cfg.setExtSignEndpoint("QLVB");
        when(configs.fetch("BBKN")).thenReturn(cfg);
        when(policies.approvalMethodConfig(any(DocTypeConfigDto.class), any())).thenReturn(of("SIM", "SIM"));

        assertThat(service.resolve("BBKN", null).submitModes()).containsExactly("EXT_SYSTEM", "EXTERNAL");
        assertThat(service.requireSubmit(doc, "EXTERNAL", null)).isNull();
    }

    @Test
    void remoteKhongKhaDungKhiSignPdfChuaBat_hoacLoiDb_biLoc() {
        config(of("REMOTE", "REMOTE", "SIM"), true, false); // isConfigured() trả false cả khi lỗi DB (SignApiClient nuốt + log)

        assertThat(service.resolve("BBKN", null).signMethods()).containsExactly("SIM");
    }

    @Test
    void khongCoHinhThucNoiBo_externalThenInternal_400_khongRoiVeCongTacToanHeThong() {
        config(of(null, "EXTERNAL"), true, true);
        var m = service.resolve("BBKN", null);

        assertThatThrownBy(() -> service.requireInternalDefault(m)).isInstanceOfSatisfying(SimSignException.class, e -> {
            assertThat(e.status()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.code()).isEqualTo("APPROVAL_METHOD_NOT_ALLOWED");
            assertThat(e.getMessage()).contains("approval.method.noInternal");
        });

        config(of("SIM", "SIM", "EXTERNAL"), true, true);
        assertThat(service.requireInternalDefault(service.resolve("BBKN", null))).isEqualTo("SIM");
    }

    @Test
    void ngucanhApplyWhenCoTruongDong_tuChungTu() {
        config(of("SIM", "SIM"), true, true);
        when(workflow.getAttrs(doc)).thenReturn(Map.of("LOAI_HANG", "VT"));

        service.requireMethod(doc, "SIM");

        var ctx = org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(policies).approvalMethodConfig(any(DocTypeConfigDto.class), ctx.capture());
        assertThat(ctx.getValue()).containsEntry("LOAI_HANG", "VT").containsEntry("DIRECTION", "IMPORT");
    }

    @Test
    void pinOnWeb_chiKhiSimBatVaTemplateCoPin() {
        config(of("SIM", "SIM"), true, true);
        when(sim.pinOnWeb()).thenReturn(true);
        assertThat(service.resolve("BBKN", null).pinOnWeb()).isTrue();

        when(sim.pinOnWeb()).thenReturn(false);
        assertThat(service.resolve("BBKN", null).pinOnWeb()).isFalse();
    }

    @Test
    void coId_tinhApplyWhenTheoNguCanhChungTu_vaLayMaLoaiTuChungTu() {
        config(of("SIM", "SIM"), true, true);
        when(repo.findActiveById(7L)).thenReturn(Optional.of(doc));

        var m = service.resolve(null, 7L);

        assertThat(m.signMethods()).containsExactly("SIM");
        verify(policies).approvalMethodConfig(any(DocTypeConfigDto.class), eq(Map.of("DIRECTION", "IMPORT")));
    }

    @Test
    void externalStaysPending_chiTinhKhiCoId_theoPolicyCuaChungTu() {
        config(of("SIM", "SIM", "EXTERNAL"), true, true);
        when(repo.findActiveById(7L)).thenReturn(Optional.of(doc));
        when(policies.externalStaysPending(doc)).thenReturn(true);

        assertThat(service.resolve(null, 7L).externalStaysPending()).isTrue();
        // Theo loại (chưa có chứng từ) không đánh giá được policy ⇒ false
        assertThat(service.resolve("BBKN", null).externalStaysPending()).isFalse();
    }

    @Test
    void externalStaysPending_khongCoExternalTrongHinhThuc_luonFalse() {
        config(of("SIM", "SIM"), true, true);
        when(policies.externalStaysPending(doc)).thenReturn(true);

        var m = service.resolve(doc);

        assertThat(m.submitModes()).doesNotContain("EXTERNAL");
        assertThat(m.externalStaysPending()).isFalse();
    }

    @Test
    void coIdKhongTonTai_baoLoi_thieuMaLoai_baoLoi() {
        when(repo.findActiveById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolve("BBKN", 9L)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.resolve(" ", null)).isInstanceOf(ValidationException.class);
    }

    // ------------------------------------------------------------------ kiểm lúc Gửi duyệt

    @Test
    void submit_internalMotHinhThuc_tuLay() {
        config(of(null, "REMOTE"), true, true);

        assertThat(service.requireSubmit(doc, "INTERNAL", null)).isEqualTo("REMOTE");
        assertThat(service.requireSubmit(doc, "INTERNAL", "remote")).isEqualTo("REMOTE");
    }

    @Test
    void submit_nhieuHinhThucMaKhongChon_400Required_chonDuoc_chonSaiBi400() {
        config(of("SIM", "SIM", "REMOTE"), true, true);

        assertThatThrownBy(() -> service.requireSubmit(doc, "INTERNAL", null)).isInstanceOfSatisfying(
                SimSignException.class, e -> assertThat(e.code()).isEqualTo("APPROVAL_METHOD_REQUIRED"));
        assertThat(service.requireSubmit(doc, "INTERNAL", "SIM")).isEqualTo("SIM");
        assertNotAllowed(() -> service.requireSubmit(doc, "INTERNAL", "USB"));
    }

    @Test
    void submit_hinhThucKhongThuocDanhSach_400() {
        config(of("SIM", "SIM", "EXTERNAL"), true, true);

        assertNotAllowed(() -> service.requireSubmit(doc, "INTERNAL", "REMOTE"));
    }

    @Test
    void submit_modeKhongDuocPhep_400() {
        config(of("SIM", "SIM"), true, true);

        assertNotAllowed(() -> service.requireSubmit(doc, "EXTERNAL", null));
        assertNotAllowed(() -> service.requireSubmit(doc, "FAX", null));
    }

    @Test
    void submit_externalDuocCauHinh_khongCanHinhThucKy() {
        config(of("SIM", "SIM", "EXTERNAL"), true, true);

        assertThat(service.requireSubmit(doc, "EXTERNAL", null)).isNull();
    }

    @Test
    void submit_externalKhiCoQlvb_duongDuPhongKhongBiChan() {
        DocTypeConfigDto cfg = new DocTypeConfigDto();
        cfg.setExtSignEndpoint("QLVB");
        when(configs.fetch("BBKN")).thenReturn(cfg);

        assertThat(service.requireSubmit(doc, "EXTERNAL", null)).isNull();
        assertNotAllowed(() -> service.requireSubmit(doc, "INTERNAL", null));
    }

    @Test
    void submitPolicy_simHoanKy_remoteTuKyVaGhiCertType_nullLaCongTacToanHeThong() {
        assertThat(service.submitPolicy("SIM").deferSubmitSigning()).isTrue();
        var remote = service.submitPolicy("REMOTE");
        assertThat(remote.deferSubmitSigning()).isFalse();
        assertThat(remote.remoteCertType()).isEqualTo("REMOTE");
        when(sim.enabled()).thenReturn(true);
        assertThat(service.submitPolicy(null).deferSubmitSigning()).isTrue();
    }

    // ------------------------------------------------------------------ Phê duyệt

    @Test
    void pheDuyetRemote_chiKhiRemoteThuocDanhSachCuaChungTu() {
        config(of("SIM", "SIM", "REMOTE"), true, true);
        ApprovalMethodPolicy ok = service.approvePolicy(doc, "REMOTE");
        assertThat(ok.legacyApproveRefusal()).isNull();
        assertThat(ok.remoteCertType()).isEqualTo("REMOTE");
        assertThat(service.approvePolicy(doc, null).legacyApproveRefusal()).isNull();

        config(of("SIM", "SIM"), true, true);
        assertNotAllowed(() -> service.approvePolicy(doc, "REMOTE"));
        assertNotAllowed(() -> service.approvePolicy(doc, null));
    }

    @Test
    void pheDuyet_signMethodKhongPhaiRemote_400() {
        config(of("SIM", "SIM", "REMOTE"), true, true);

        assertNotAllowed(() -> service.approvePolicy(doc, "SIM"));
    }

    @Test
    void kySim_chiKhiSimThuocDanhSachCuaChungTu() {
        config(of("REMOTE", "REMOTE"), true, true);
        assertNotAllowed(() -> service.requireMethod(doc, "SIM"));

        config(of("SIM", "SIM"), true, true);
        service.requireMethod(doc, "SIM");
    }

    @Test
    void khongKhaiBao_simBat_pheDuyetRemoteBi400() {
        config(ApprovalMethodConfig.UNSET, true, true);

        assertNotAllowed(() -> service.approvePolicy(doc, null));
    }
}
