package com.fis.approval.resolve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.approval.model.ApprovalTarget;
import com.fis.bpm.client.dto.ApprovalStepDefDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Vai ký theo kho: ưu tiên riêng-hồ-sơ > theo kho > mẫu chung > mặc định; validateAll và người chọn dùng vai hiệu lực. */
class ApproverResolverWarehouseRoleTest {

    private static final String PK = "NHAP_X";

    private final WorkflowReadFacadeService read = mock(WorkflowReadFacadeService.class);
    private final ApproverOverrideDao dao = mock(ApproverOverrideDao.class);
    private final RoleScopeDao roles = mock(RoleScopeDao.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final ApproverResolver resolver = new ApproverResolver(read, dao, roles, messages);

    // kho 12 → Phó cục trưởng; kho khác → Cục trưởng (mặc định)
    private final ApprovalStepDefDto step = StepRoleTest.step("DIRECTOR", "BRANCH", 12L, "DEPUTY", "BRANCH");

    ApproverResolverWarehouseRoleTest() {
        step.setName("Duyệt");
        when(messages.getMessage(anyString(), any(Object[].class)))
                .thenAnswer(i -> i.getArgument(0) + Arrays.deepToString(i.getArguments()));
        when(roles.resolve(12L, "BRANCH", "DEPUTY"))
                .thenReturn(new RoleScopeDao.Resolution("DEPUTY@BRANCH:1", List.of("pho.cuc")));
        when(roles.resolve(12L, "BRANCH", "DIRECTOR"))
                .thenReturn(new RoleScopeDao.Resolution("DIRECTOR@BRANCH:1", List.of("cuc.truong")));
        when(roles.resolve(13L, "BRANCH", "DIRECTOR"))
                .thenReturn(new RoleScopeDao.Resolution("DIRECTOR@BRANCH:1", List.of("cuc.truong")));
    }

    private static ApprovalTarget target(Long orgId) {
        return ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(5L).processKey(PK).orgId(orgId)
                .initiator("nguoi.lap").build();
    }

    @Test
    void khoKhaiThiDungVaiCuaDong_khoKhacThiDungVaiMacDinh() {
        assertThat(resolver.resolveOne(target(12L), step, null).candidates()).containsExactly("pho.cuc");
        assertThat(resolver.resolveOne(target(13L), step, null).candidates()).containsExactly("cuc.truong");
    }

    @Test
    void dongMauChungThuaDongTheoKho_nhungKhoKhongKhaiVanDungDongMau() {
        var tpl = new ApproverOverride("*", "k", "MANUAL", null, null, "mau.nguoi");
        assertThat(resolver.resolveOne(target(12L), step, tpl).candidates()).containsExactly("pho.cuc");
        assertThat(resolver.resolveOne(target(13L), step, tpl).assignee()).isEqualTo("mau.nguoi");
        var tplRole = new ApproverOverride("*", "k", "ROLE_SCOPE", "QUALITY_HEAD", "BRANCH", null);
        assertThat(resolver.resolveOne(target(12L), step, tplRole).candidates()).containsExactly("pho.cuc");
    }

    @Test
    void dongRiengCuaHoSoThangDongTheoKho() {
        var manual = new ApproverOverride("DOC_HEADER:5", "k", "MANUAL", null, null, "chi.dinh");
        assertThat(resolver.resolveOne(target(12L), step, manual).assignee()).isEqualTo("chi.dinh");
        when(roles.resolve(12L, "SITE", "KEEPER"))
                .thenReturn(new RoleScopeDao.Resolution("KEEPER@SITE:9", List.of("thu.kho")));
        var roleScope = new ApproverOverride("DOC_HEADER:5", "k", "ROLE_SCOPE", "KEEPER", "SITE", null);
        assertThat(resolver.resolveOne(target(12L), step, roleScope).candidates()).containsExactly("thu.kho");
    }

    @Test
    void khoChaHoacConKhongKhop() {
        when(roles.resolve(1L, "BRANCH", "DIRECTOR"))
                .thenReturn(new RoleScopeDao.Resolution("DIRECTOR@BRANCH:1", List.of("cuc.truong")));
        assertThat(resolver.resolveOne(target(1L), step, null).candidates()).containsExactly("cuc.truong");
    }

    @Test
    void nguoiChonTrenHoSoTheoVaiHieuLuc() {
        when(roles.resolve(12L, "BRANCH", "DEPUTY"))
                .thenReturn(new RoleScopeDao.Resolution("DEPUTY@BRANCH:1", List.of("pho.cuc", "pho.khac")));
        var chosen = target(12L).toBuilder().chosenSigners(Map.of("DEPUTY", "pho.khac", "DIRECTOR", "cuc.truong")).build();
        assertThat(resolver.resolveOne(chosen, step, null).assignee()).isEqualTo("pho.khac");
    }

    @Test
    void validateAll_dungVaiTheoKho_thieuNguoiGiuVaiThiBaoLoiNoiRoKho() {
        when(read.definitionSteps(eq(PK), anyString())).thenReturn(List.of(step));
        when(dao.load(PK, "DOC_HEADER:5")).thenReturn(Map.of());
        assertThat(resolver.resolveAll(target(12L)).get("k").candidates()).containsExactly("pho.cuc");

        // kho 12: vai ghi đè DEPUTY không ai giữ => cùng kiểu lỗi roleScopeEmpty, kèm vai ghi đè + kho
        when(roles.resolve(12L, "BRANCH", "DEPUTY")).thenReturn(new RoleScopeDao.Resolution("g", List.of()));
        var kho12 = target(12L);
        assertThatThrownBy(() -> resolver.resolveAll(kho12))
                .isInstanceOf(ValidationException.class)
                .hasMessageStartingWith("approval.roleScopeEmpty")
                .hasMessageContaining("DEPUTY").hasMessageContaining("12");
        // kho khác không bị ảnh hưởng
        assertThat(resolver.resolveAll(target(13L)).get("k").candidates()).containsExactly("cuc.truong");
    }
}
