package com.fis.approval.resolve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.model.ApprovalTarget;
import com.fis.bpm.client.dto.ApprovalStepDefDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Người ký lấy từ QUY TRÌNH (signRole × scopeLevel); WF_APPROVER_ASSIGNMENT chỉ để đè. */
class ApproverResolverTest {

    private final WorkflowReadFacadeService read = mock(WorkflowReadFacadeService.class);
    private final ApproverOverrideDao dao = mock(ApproverOverrideDao.class);
    private final RoleScopeDao roles = mock(RoleScopeDao.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final ApproverResolver resolver = new ApproverResolver(read, dao, roles, messages);

    private final ApprovalTarget target = ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(5L)
            .processKey("NHAP_X").orgId(16L).initiator("thukho.nhakhoa2").build();

    ApproverResolverTest() {
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
    }

    private static ApprovalStepDefDto step(String key, String role, String scope) {
        ApprovalStepDefDto s = new ApprovalStepDefDto();
        s.setStepKey(key);
        s.setName(key);
        s.setSignRole(role);
        s.setScopeLevel(scope);
        return s;
    }

    @Test
    void khongCoDongDe_layVaiTuBpmn_vaCreatorLaNguoiLap() {
        when(roles.resolve(16L, "SITE", "SITE_HEAD"))
                .thenReturn(new RoleScopeDao.Resolution("SITE_HEAD@SITE:9", List.of("tdk.phucly")));

        var head = resolver.resolveOne(target, step("tdk", "SITE_HEAD", "SITE"), null);
        assertThat(head.assignee()).isNull();
        assertThat(head.candidates()).containsExactly("tdk.phucly");

        var creator = resolver.resolveOne(target, step("lap", "CREATOR", null), null);
        assertThat(creator.assignee()).isEqualTo("thukho.nhakhoa2");
        verify(roles, never()).resolve(16L, null, "CREATOR");
    }

    @Test
    void dongDe_manual_creator_roleScope() {
        var manual = resolver.resolveOne(target, step("a", "SITE_HEAD", "SITE"),
                new ApproverOverride("*", "a", "MANUAL", null, null, "lanhdao.chicuc"));
        assertThat(manual.assignee()).isEqualTo("lanhdao.chicuc");

        var creator = resolver.resolveOne(target, step("b", null, null),
                new ApproverOverride("*", "b", "CREATOR", null, null, null));
        assertThat(creator.assignee()).isEqualTo("thukho.nhakhoa2");

        when(roles.resolve(16L, "BRANCH", "QUALITY_HEAD"))
                .thenReturn(new RoleScopeDao.Resolution("QUALITY_HEAD@BRANCH:6", List.of("tp.ktbq")));
        var scoped = resolver.resolveOne(target, step("c", "SITE_HEAD", "SITE"),
                new ApproverOverride("*", "c", "ROLE_SCOPE", "QUALITY_HEAD", "BRANCH", null));
        assertThat(scoped.candidates()).containsExactly("tp.ktbq");
    }

    @Test
    void buocChuaKhaiNguoiKy_hoacKhongAiGiuVai_thiBaoLoi() {
        ApprovalStepDefDto unconfigured = step("x", null, null);
        assertThatThrownBy(() -> resolver.resolveOne(target, unconfigured, null))
                .isInstanceOf(ValidationException.class).hasMessage("approval.stepNotConfigured");
        when(roles.resolve(16L, "DEPT", "DEPT_LEADER")).thenReturn(new RoleScopeDao.Resolution("g", List.of()));
        ApprovalStepDefDto nobodyHolds = step("y", "DEPT_LEADER", "DEPT");
        assertThatThrownBy(() -> resolver.resolveOne(target, nobodyHolds, null))
                .isInstanceOf(ValidationException.class).hasMessage("approval.roleScopeEmpty");
        ApprovalStepDefDto manualStep = step("z", "SITE_HEAD", "SITE");
        ApproverOverride blankAssignee = new ApproverOverride("*", "z", "MANUAL", null, null, " ");
        assertThatThrownBy(() -> resolver.resolveOne(target, manualStep, blankAssignee))
                .isInstanceOf(ValidationException.class).hasMessage("approval.manualNoAssignee");
    }

    @Test
    void nguoiChonTrenHoSo_thangDongMauChung_thuaDongRiengCuaHoSo() {
        ApprovalTarget chosen = target.toBuilder().chosenSigners(Map.of("SITE_HEAD", "TDK.Khac")).build();
        when(roles.resolve(16L, "SITE", "SITE_HEAD"))
                .thenReturn(new RoleScopeDao.Resolution("SITE_HEAD@SITE:9", List.of("tdk.phucly", "tdk.khac")));

        // trả đúng username chuẩn của người giữ vai (không phân biệt hoa thường khi so)
        assertThat(resolver.resolveOne(chosen, step("tdk", "SITE_HEAD", "SITE"), null).assignee()).isEqualTo("tdk.khac");
        assertThat(resolver.resolveOne(chosen, step("tdk", "SITE_HEAD", "SITE"),
                new ApproverOverride("*", "*", "CREATOR", null, null, null)).assignee()).isEqualTo("tdk.khac");
        assertThat(resolver.resolveOne(chosen, step("tdk", "SITE_HEAD", "SITE"),
                new ApproverOverride("DOC_HEADER:5", "tdk", "MANUAL", null, null, "lanhdao.chicuc")).assignee())
                .isEqualTo("lanhdao.chicuc");
    }

    @Test
    void nguoiChonKhongGiuVaiODonViCuaBuoc_thiGiaoTheoCauHinh_khongGiaoNguoiNgoai() {
        ApprovalTarget chosen = target.toBuilder().chosenSigners(Map.of("SITE_HEAD", "tdk.chicuc.khac")).build();
        when(roles.resolve(16L, "SITE", "SITE_HEAD"))
                .thenReturn(new RoleScopeDao.Resolution("SITE_HEAD@SITE:9", List.of("tdk.phucly")));

        var byRole = resolver.resolveOne(chosen, step("tdk", "SITE_HEAD", "SITE"), null);
        assertThat(byRole.assignee()).isNull();
        assertThat(byRole.candidates()).containsExactly("tdk.phucly");
        // có dòng mẫu chung MANUAL thì quay về dòng đó
        assertThat(resolver.resolveOne(chosen, step("tdk", "SITE_HEAD", "SITE"),
                new ApproverOverride("*", "tdk", "MANUAL", null, null, "lanhdao.chicuc")).assignee())
                .isEqualTo("lanhdao.chicuc");
    }

    @Test
    void roleScopeDoiVai_xetNguoiChonTheoVaiHieuLuc_dongRiengThiBoQuaNguoiChon() {
        ApprovalTarget chosen = target.toBuilder()
                .chosenSigners(Map.of("SITE_HEAD", "tdk.phucly", "QUALITY_HEAD", "tp.ktbq")).build();
        when(roles.resolve(16L, "BRANCH", "QUALITY_HEAD"))
                .thenReturn(new RoleScopeDao.Resolution("QUALITY_HEAD@BRANCH:6", List.of("tp.ktbq", "tp.khac")));

        // mẫu chung đổi SITE_HEAD → QUALITY_HEAD: người chọn theo vai hiệu lực, không theo vai BPMN
        assertThat(resolver.resolveOne(chosen, step("c", "SITE_HEAD", "SITE"),
                new ApproverOverride("*", "c", "ROLE_SCOPE", "QUALITY_HEAD", "BRANCH", null)).assignee())
                .isEqualTo("tp.ktbq");
        // dòng riêng của hồ sơ (kể cả ROLE_SCOPE) ⇒ bỏ qua người chọn, giao theo vai
        var docRow = resolver.resolveOne(chosen, step("c", "SITE_HEAD", "SITE"),
                new ApproverOverride("DOC_HEADER:5", "c", "ROLE_SCOPE", "QUALITY_HEAD", "BRANCH", null));
        assertThat(docRow.assignee()).isNull();
        assertThat(docRow.candidates()).containsExactly("tp.ktbq", "tp.khac");
    }
}
