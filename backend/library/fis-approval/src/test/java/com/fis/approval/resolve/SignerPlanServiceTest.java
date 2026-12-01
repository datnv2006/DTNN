package com.fis.approval.resolve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.engine.SignerDirectory;
import com.fis.approval.model.ApprovalTarget;
import com.fis.bpm.client.dto.ApprovalStepDefDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Popup Gửi duyệt chọn người ký (hanx 12/10): mặc định theo vai / người tick trên form, chọn người khác = dòng MANUAL
 * riêng hồ sơ, người chọn phải có quyền Tác động ở chuỗi kho. Quy trình mẫu: Người lập → Thủ kho → Trưởng điểm kho.
 */
class SignerPlanServiceTest {

    private static final String PK = "NHAP_X";
    private static final String BK = "DOC_HEADER:5";
    private static final Map<String, Object> VARS = Map.of("docTypeCode", "BBBGHSO");

    private final WorkflowReadFacadeService read = mock(WorkflowReadFacadeService.class);
    private final ApproverOverrideDao dao = mock(ApproverOverrideDao.class);
    private final RoleScopeDao roles = mock(RoleScopeDao.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<SignerDirectory> directory = mock(ObjectProvider.class);
    private final SignerPlanService service = new SignerPlanService(read, dao,
            new ApproverResolver(read, dao, roles, messages), roles, directory, messages);

    private final Map<String, ApproverOverride> merged = new HashMap<>();

    SignerPlanServiceTest() {
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        when(read.definitionSteps(eq(PK), anyString())).thenReturn(List.of(step("lap", "CREATOR", null),
                step("thuKho", "KEEPER", "SITE"), step("tdk", "SITE_HEAD", "SITE")));
        when(dao.load(PK, ApproverOverride.TEMPLATE_KEY)).thenReturn(Map.of());
        when(dao.load(PK, BK)).thenReturn(merged);
        when(roles.resolve(16L, "SITE", "KEEPER")).thenReturn(new RoleScopeDao.Resolution("KEEPER@SITE:9", List.of("thukho.a")));
        when(roles.resolve(16L, "SITE", "SITE_HEAD")).thenReturn(new RoleScopeDao.Resolution("SITE_HEAD@SITE:9",
                List.of("tdk.1", "tdk.2")));
        when(roles.editors(16L)).thenReturn(List.of(editor("thukho.a"), editor("thukho.b"), editor("tdk.1")));
    }

    private static ApprovalTarget target(Map<String, String> chosen) {
        return ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(5L).processKey(PK).orgId(16L)
                .initiator("nguoi.lap").chosenSigners(chosen).build();
    }

    private static ApprovalStepDefDto step(String key, String role, String scope) {
        ApprovalStepDefDto s = new ApprovalStepDefDto();
        s.setStepKey(key);
        s.setName(key);
        s.setSignRole(role);
        s.setScopeLevel(scope);
        return s;
    }

    private static RoleScopeDao.Editor editor(String username) {
        return new RoleScopeDao.Editor(username, username.toUpperCase(), null, null, 9L, "Điểm kho");
    }

    private static SignerPlanService.StepPlan stepOf(SignerPlanService.SignerPlan plan, String key) {
        return plan.steps().stream().filter(s -> s.stepKey().equals(key)).findFirst().orElseThrow();
    }

    @Test
    void plan_macDinhTheoVai_nguoiLapKhongDoiDuoc_vaiNhieuNguoiPhaiChon() {
        var plan = service.plan(target(Map.of()), VARS);

        assertThat(stepOf(plan, "lap").editable()).isFalse();
        assertThat(stepOf(plan, "lap").defaultUsername()).isEqualTo("nguoi.lap");
        assertThat(stepOf(plan, "thuKho").defaultUsername()).isEqualTo("thukho.a");
        assertThat(stepOf(plan, "tdk").defaultUsername()).isNull();
        assertThat(stepOf(plan, "tdk").defaultCandidates()).containsExactly("tdk.1", "tdk.2");
        assertThat(plan.editors()).hasSize(3);
    }

    @Test
    void plan_nguoiTickTrenFormLaMacDinh_dongManualRiengLaNguoiDaChon() {
        when(roles.resolve(16L, "SITE", "KEEPER"))
                .thenReturn(new RoleScopeDao.Resolution("KEEPER@SITE:9", List.of("thukho.a", "thukho.tick")));
        merged.put("tdk", new ApproverOverride(BK, "tdk", ApproverOverride.MODE_MANUAL, null, null, "tdk.1"));

        var plan = service.plan(target(Map.of("KEEPER", "thukho.tick")), VARS);

        assertThat(stepOf(plan, "thuKho").defaultUsername()).isEqualTo("thukho.tick");
        assertThat(stepOf(plan, "tdk").chosenUsername()).isEqualTo("tdk.1");
        assertThat(stepOf(plan, "thuKho").chosenUsername()).isNull();
    }

    @Test
    void save_ghiNguoiKhac_boChonKhiTrungMacDinhHoacTrong() {
        service.save(target(Map.of()), VARS, Map.of("thuKho", "THUKHO.B", "tdk", "tdk.1"), "nguoi.lap");

        verify(dao).saveManual(PK, BK, "thuKho", "thukho.b", "THUKHO.B", "nguoi.lap");
        verify(dao).saveManual(PK, BK, "tdk", "tdk.1", "TDK.1", "nguoi.lap");
        verify(dao).deactivateManual(PK, BK, "lap", "nguoi.lap");

        service.save(target(Map.of()), VARS, Map.of("thuKho", "thukho.a"), "nguoi.lap");
        verify(dao).deactivateManual(PK, BK, "thuKho", "nguoi.lap");
    }

    @Test
    void save_chanNguoiNgoaiChuoiKho_buocNguoiLap_vaBuocLa() {
        ApprovalTarget doc = target(Map.of());
        Map<String, String> outsider = Map.of("thuKho", "nguoi.ngoai");
        Map<String, String> creatorStep = Map.of("lap", "thukho.b");
        Map<String, String> unknownStep = Map.of("khongCo", "thukho.b");
        assertThatThrownBy(() -> service.save(doc, VARS, outsider, "x"))
                .isInstanceOf(ValidationException.class).hasMessage("approval.signer.notEditor");
        assertThatThrownBy(() -> service.save(doc, VARS, creatorStep, "x"))
                .isInstanceOf(ValidationException.class).hasMessage("approval.signer.notEditable");
        assertThatThrownBy(() -> service.save(doc, VARS, unknownStep, "x"))
                .isInstanceOf(ValidationException.class).hasMessage("approval.signer.unknownStep");
        verify(dao, never()).saveManual(any(), any(), any(), any(), any(), any());
    }

    @Test
    void appliesTo_chiGiuBuocCuaNhanhLoaiChungTu_vaAppliesWhen() {
        ApprovalStepDefDto common = step("k", "KEEPER", "SITE");
        ApprovalStepDefDto bbbghso = step("BBBGHSO_k1", "QUALITY_HEAD", "BRANCH");
        bbbghso.setDocType("BBBGHSO");
        ApprovalStepDefDto truocNhap = step("BBLM_k1", "SITE_HEAD", "SITE");
        truocNhap.setDocType("BBLM");
        truocNhap.setAppliesWhen(List.of("INSPECTION_KIND=0"));
        ApprovalStepDefDto sauNhap = step("SAU_BBLM_k1", "SITE_HEAD", "SITE");
        sauNhap.setDocType("BBLM");
        sauNhap.setAppliesWhen(List.of("INSPECTION_KIND=1"));

        assertThat(SignerPlanService.appliesTo(common, VARS)).isTrue();
        assertThat(SignerPlanService.appliesTo(bbbghso, VARS)).isTrue();
        assertThat(SignerPlanService.appliesTo(truocNhap, VARS)).isFalse();
        Map<String, Object> bblm = new HashMap<>(Map.of("docTypeCode", "BBLM"));
        assertThat(SignerPlanService.appliesTo(truocNhap, bblm)).isTrue();
        assertThat(SignerPlanService.appliesTo(sauNhap, bblm)).isFalse();
        bblm.put("inspectionKind", "1");
        assertThat(SignerPlanService.appliesTo(truocNhap, bblm)).isFalse();
        assertThat(SignerPlanService.appliesTo(sauNhap, bblm)).isTrue();
    }

    @Test
    void plan_hienVaiHieuLucTheoKho_khoKhongKhaiThiVaiMacDinh() {
        ApprovalStepDefDto tdk = StepRoleTest.step("SITE_HEAD", "SITE", 16L, "KEEPER", "SITE");
        tdk.setStepKey("tdk");
        tdk.setName("tdk");
        ApprovalStepDefDto lap = StepRoleTest.step("CREATOR", null, 16L, "KEEPER", "SITE");
        lap.setStepKey("lap");
        lap.setName("lap");
        when(read.definitionSteps(eq(PK), anyString())).thenReturn(List.of(lap, tdk));

        var plan = service.plan(target(Map.of()), VARS);

        // kho 16 khai: tdk ký bằng KEEPER (1 người => mặc định), bước "lap" không còn là Người lập => chọn tay được
        assertThat(stepOf(plan, "tdk").signRole()).isEqualTo("KEEPER");
        assertThat(stepOf(plan, "tdk").defaultUsername()).isEqualTo("thukho.a");
        assertThat(stepOf(plan, "lap").signRole()).isEqualTo("KEEPER");
        assertThat(stepOf(plan, "lap").editable()).isTrue();

        // kho khác (không khai) => vai mặc định; kho 17 chưa có người giữ vai => báo lỗi ở bước, không văng
        when(roles.resolve(17L, "SITE", "SITE_HEAD")).thenReturn(new RoleScopeDao.Resolution("g", List.of("tdk.17")));
        ApprovalTarget other = ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(5L).processKey(PK)
                .orgId(17L).initiator("nguoi.lap").build();
        var planOther = service.plan(other, VARS);
        assertThat(stepOf(planOther, "tdk").signRole()).isEqualTo("SITE_HEAD");
        assertThat(stepOf(planOther, "tdk").defaultUsername()).isEqualTo("tdk.17");
        assertThat(stepOf(planOther, "lap").editable()).isFalse();
    }
}
