package com.fis.approval.resolve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.approval.model.ApprovalTarget;
import com.fis.bpm.client.dto.ApprovalStepDefDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import com.fis.core.helper.MessageHelper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Deploy lại quy trình khi hồ sơ đang chạy: v1 kho 12 → vai X, v2 kho 12 → vai Y. Hồ sơ đang chạy trên v1 vẫn ra X ở bước
 * chưa tới; hồ sơ nộp mới (chưa có instance) ra Y. {@link FakeBpm} bắt chước hợp đồng của bpm-service: có instance đang
 * chạy theo businessKey thì đọc version của instance, không thì latest.
 */
class ApproverResolverPinnedVersionTest {

    private static final String PK = "NHAP_X";

    /** v1: kho 12 → X; v2: kho 12 → Y. */
    private static final List<ApprovalStepDefDto> V1 = List.of(StepRoleTest.step("DIRECTOR", "BRANCH", 12L, "X", "BRANCH"));
    private static final List<ApprovalStepDefDto> V2 = List.of(StepRoleTest.step("DIRECTOR", "BRANCH", 12L, "Y", "BRANCH"));

    private final FakeBpm bpm = new FakeBpm();
    private final ApproverOverrideDao dao = mock(ApproverOverrideDao.class);
    private final RoleScopeDao roles = mock(RoleScopeDao.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final ApproverResolver resolver = new ApproverResolver(bpm.read, dao, roles, messages);

    ApproverResolverPinnedVersionTest() {
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        when(dao.load(anyString(), anyString())).thenReturn(Map.of());
        when(roles.resolve(12L, "BRANCH", "X")).thenReturn(new RoleScopeDao.Resolution("X@BRANCH:1", List.of("nguoi.x")));
        when(roles.resolve(12L, "BRANCH", "Y")).thenReturn(new RoleScopeDao.Resolution("Y@BRANCH:1", List.of("nguoi.y")));
    }

    private static ApprovalTarget target(long docId) {
        return ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(docId).processKey(PK).orgId(12L)
                .initiator("nguoi.lap").build();
    }

    @Test
    void hoSoDangChayTrenV1_vanRaVaiX_sauKhiDeployV2() {
        bpm.deploy(V1);
        bpm.start("DOC_HEADER:1");         // instance gắn v1
        bpm.deploy(V2);                    // triển khai lại giữa chừng

        assertThat(resolver.resolve(target(1), "k", "Duyệt").candidates()).containsExactly("nguoi.x");
    }

    @Test
    void hoSoNopMoiSauKhiDeployV2_raVaiY_ca_resolveAllLanResolve() {
        bpm.deploy(V1);
        bpm.deploy(V2);

        assertThat(resolver.resolveAll(target(2)).get("k").candidates()).containsExactly("nguoi.y");
        bpm.start("DOC_HEADER:2");         // instance mới start trên latest = v2
        assertThat(resolver.resolve(target(2), "k", "Duyệt").candidates()).containsExactly("nguoi.y");
    }

    @Test
    void haiHoSoCungLuc_moiHoSoTheoVersionCuaMinh() {
        bpm.deploy(V1);
        bpm.start("DOC_HEADER:1");
        bpm.deploy(V2);
        bpm.start("DOC_HEADER:3");

        assertThat(resolver.resolve(target(1), "k", null).candidates()).containsExactly("nguoi.x");
        assertThat(resolver.resolve(target(3), "k", null).candidates()).containsExactly("nguoi.y");
    }

    @Test
    void instanceDaKetThuc_nopLaiDungBanMoiNhat() {
        bpm.deploy(V1);
        bpm.start("DOC_HEADER:1");
        bpm.deploy(V2);
        bpm.end("DOC_HEADER:1");           // bị từ chối → người lập nộp lại sẽ start instance mới trên v2

        assertThat(resolver.resolveAll(target(1)).get("k").candidates()).containsExactly("nguoi.y");
    }

    /** Bản mô phỏng hợp đồng {@code definitionSteps(procDefKey, businessKey)} của bpm-service. */
    private static final class FakeBpm {
        final WorkflowReadFacadeService read = mock(WorkflowReadFacadeService.class);
        private final List<List<ApprovalStepDefDto>> versions = new java.util.ArrayList<>();
        private final java.util.Map<String, List<ApprovalStepDefDto>> running = new java.util.HashMap<>();

        FakeBpm() {
            when(read.definitionSteps(anyString(), any())).thenAnswer(i -> {
                String bk = i.getArgument(1);
                List<ApprovalStepDefDto> pinned = bk == null ? null : running.get(bk);
                return copy(pinned != null ? pinned : versions.get(versions.size() - 1));
            });
        }

        void deploy(List<ApprovalStepDefDto> steps) {
            versions.add(steps);
        }

        void start(String businessKey) {
            running.put(businessKey, versions.get(versions.size() - 1));
        }

        void end(String businessKey) {
            running.remove(businessKey);
        }

        /** Client thật nhận bản deserialize mới mỗi lần (resolve còn setName) — không dùng chung object giữa các lần gọi. */
        private static List<ApprovalStepDefDto> copy(List<ApprovalStepDefDto> src) {
            return src.stream().map(s -> {
                ApprovalStepDefDto c = new ApprovalStepDefDto();
                c.setStepKey(s.getStepKey());
                c.setName(s.getName());
                c.setSignRole(s.getSignRole());
                c.setScopeLevel(s.getScopeLevel());
                c.getSignRoleByWarehouse().addAll(s.getSignRoleByWarehouse());
                return c;
            }).toList();
        }
    }
}
