package com.fis.approval.resolve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.approval.model.ApprovalTarget;
import com.fis.bpm.client.dto.ApprovalStepDefDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import com.fis.core.helper.MessageHelper;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Chân người lập ký trước (md QLCL Tổng quan §4): bước đầu tiên theo thứ tự luồng mà người lập là người nhận. Quy trình mẫu
 * BBKTDK: Thủ kho → KTV bảo quản → Trưởng/Phó trưởng điểm kho; người lập là Trưởng điểm kho.
 */
class InitiatorStepFinderTest {

    private static final String PK = "QLCL_X";
    private static final String BK = "DOC_HEADER:3781";

    private final WorkflowReadFacadeService read = mock(WorkflowReadFacadeService.class);
    private final ApproverOverrideDao dao = mock(ApproverOverrideDao.class);
    private final RoleScopeDao roles = mock(RoleScopeDao.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final InitiatorStepFinder finder =
            new InitiatorStepFinder(read, dao, new ApproverResolver(read, dao, roles, messages));

    InitiatorStepFinderTest() {
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        when(dao.load(PK, BK)).thenReturn(Map.of());
        when(read.definitionSteps(eq(PK), anyString())).thenReturn(List.of(step("thuKho", "KEEPER", null),
                step("ktv", "TECH", null), step("tdk", "SITE_HEAD", null), step("khac", "OTHER", "BBKHAC")));
        when(roles.resolve(16L, "SITE", "KEEPER")).thenReturn(new RoleScopeDao.Resolution("K", List.of("thukho.a")));
        when(roles.resolve(16L, "SITE", "TECH")).thenReturn(new RoleScopeDao.Resolution("T", List.of("ktv.1", "ktv.2")));
        when(roles.resolve(16L, "SITE", "SITE_HEAD")).thenReturn(new RoleScopeDao.Resolution("S", List.of("tdk.a")));
        when(roles.resolve(16L, "SITE", "OTHER")).thenReturn(new RoleScopeDao.Resolution("O", List.of("tdk.a")));
    }

    private static ApprovalStepDefDto step(String key, String role, String docType) {
        ApprovalStepDefDto s = new ApprovalStepDefDto();
        s.setStepKey(key);
        s.setName(key.toUpperCase());
        s.setSignRole(role);
        s.setScopeLevel("SITE");
        s.setDocType(docType);
        return s;
    }

    private static ApprovalTarget target(Map<String, String> chosen) {
        return ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(3781L).processKey(PK).orgId(16L)
                .initiator("tdk.a").chosenSigners(chosen).processVariables(Map.of("docTypeCode", "BBKTDK")).build();
    }

    @Test
    void nguoiLapLaChanThu3_traChanThu3_kemTenBuocLamMoc() {
        assertThat(finder.firstStepOf(target(Map.of()), "TDK.A", Set.of("thuKho")))
                .isEqualTo(new InitiatorStepFinder.Step("tdk", "TDK"));
    }

    @Test
    void nguoiDuocTichOChanGiua_layChanDauTienTheoThuTuLuong() {
        // tdk.a được tích Người ký ở chân KTV (giữ vai thì giao đích danh) ⇒ chân KTV đứng trước chân Trưởng điểm kho
        when(roles.resolve(16L, "SITE", "TECH")).thenReturn(new RoleScopeDao.Resolution("T", List.of("ktv.1", "tdk.a")));

        assertThat(finder.firstStepOf(target(Map.of("TECH", "tdk.a")), "tdk.a", Set.of("thuKho")).stepKey())
                .isEqualTo("ktv");
    }

    @Test
    void boQuaBuocDaLoaiTru_vaBuocKhacNhanhLoaiChungTu() {
        assertThat(finder.firstStepOf(target(Map.of()), "tdk.a", Set.of("thuKho", "tdk"))).isNull();
    }

    @Test
    void vaiNhieuNguoiGiu_khongTinhLaNguoiNhan() {
        assertThat(finder.firstStepOf(target(Map.of()), "ktv.1", Set.of())).isNull();
    }

    @Test
    void buocKhongGiaiDuoc_boQua_khongNem() {
        when(roles.resolve(16L, "SITE", "KEEPER")).thenReturn(new RoleScopeDao.Resolution("K", List.of()));

        assertThat(finder.firstStepOf(target(Map.of()), "tdk.a", Set.of()).stepKey()).isEqualTo("tdk");
    }

    @Test
    void buocVaiNguoiLap_khongKyTruoc() {
        when(read.definitionSteps(eq(PK), anyString())).thenReturn(List.of(step("thuKho", "KEEPER", null),
                step("lap", "CREATOR", null), step("tdk", "SITE_HEAD", null)));

        assertThat(finder.firstStepOf(target(Map.of()), "tdk.a", Set.of("thuKho")).stepKey()).isEqualTo("tdk");
    }

    @Test
    void khongCoNguoiDung_traNull() {
        assertThat(finder.firstStepOf(target(Map.of()), " ", Set.of())).isNull();
    }
}
