package com.fis.approval.resolve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.model.ApprovalTarget;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import com.fis.core.helper.MessageHelper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Người ký giao đích danh trên hồ sơ ({@code assignedSigners}, vd Tổ trưởng của Tổ kiểm kê) nhận bước dù KHÔNG giữ vai
 * ở đơn vị — khác người chọn ({@code chosenSigners}) phải giữ vai. Dòng WF_APPROVER_ASSIGNMENT riêng của hồ sơ vẫn thắng.
 */
class ApproverResolverAssignedSignerTest {

    private final WorkflowReadFacadeService bpm = mock(WorkflowReadFacadeService.class);
    private final ApproverOverrideDao dao = mock(ApproverOverrideDao.class);
    private final RoleScopeDao roles = mock(RoleScopeDao.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final ApproverResolver resolver = new ApproverResolver(bpm, dao, roles, messages);

    ApproverResolverAssignedSignerTest() {
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        when(dao.load(anyString(), anyString())).thenReturn(Map.of());
        when(bpm.definitionSteps(anyString(), any())).thenReturn(List.of(StepRoleTest.step("TEAM_LEAD", null)));
        when(roles.resolve(12L, null, "TEAM_LEAD"))
                .thenReturn(new RoleScopeDao.Resolution("TEAM_LEAD:1", List.of("truong.doan")));
    }

    private static ApprovalTarget.ApprovalTargetBuilder target() {
        return ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(7L).processKey("NHAP_LTM_CLKK_DK").orgId(12L)
                .initiator("thu.ky");
    }

    @Test
    void assignedSignerTakesTheStepWithoutHoldingTheRole() {
        ApproverResolver.Assignment a = resolver.resolve(
                target().assignedSigners(Map.of("TEAM_LEAD", "to.truong")).build(), "k", "Tổ trưởng");

        assertThat(a.assignee()).isEqualTo("to.truong");
        assertThat(a.candidates()).containsExactly("to.truong");
        verify(roles, never()).resolve(any(), any(), anyString());
    }

    @Test
    void chosenSignerWhoDoesNotHoldTheRoleFallsBackToRoleHolders() {
        ApproverResolver.Assignment a = resolver.resolve(
                target().chosenSigners(Map.of("TEAM_LEAD", "to.truong")).build(), "k", "Tổ trưởng");

        assertThat(a.assignee()).isNull();
        assertThat(a.candidates()).containsExactly("truong.doan");
    }

    @Test
    void assignedSignerOfAnotherRoleDoesNotChangeTheStep() {
        ApproverResolver.Assignment a = resolver.resolve(
                target().assignedSigners(Map.of("TEAM_MEMBER", "thu.ky")).build(), "k", "Tổ trưởng");

        assertThat(a.candidates()).containsExactly("truong.doan");
    }

    @Test
    void docSpecificOverrideStillWinsOverAssignedSigner() {
        when(dao.load(anyString(), anyString())).thenReturn(Map.of("k",
                new ApproverOverride("DOC_HEADER:7", "k", ApproverOverride.MODE_MANUAL, null, null, "chi.dinh")));

        ApproverResolver.Assignment a = resolver.resolve(
                target().assignedSigners(Map.of("TEAM_LEAD", "to.truong")).build(), "k", "Tổ trưởng");

        assertThat(a.assignee()).isEqualTo("chi.dinh");
    }
}
