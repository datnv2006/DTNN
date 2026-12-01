package com.fis.configengine.service.approval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.core.util.CoreUtils;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** Cờ canSign: chỉ chứng từ Chờ duyệt ký trong hệ thống + đúng người được giao task đang mở. */
class DocSignPermissionTest {

    private ApprovalEngine engine;
    private TaskFacadeService tasks;
    private DocApprovalEngineAdapter adapter;
    private com.fis.configengine.repository.DocSignatureRepository signatures;
    private DocSignPermission permission;

    @BeforeEach
    void setUp() {
        engine = mock(ApprovalEngine.class);
        tasks = mock(TaskFacadeService.class);
        adapter = mock(DocApprovalEngineAdapter.class);
        signatures = mock(com.fis.configengine.repository.DocSignatureRepository.class);
        permission = new DocSignPermission(engine, tasks, adapter, signatures);
    }

    private static DocHeader doc(long id, String status, String mode) {
        DocHeader h = new DocHeader();
        h.setDocHeaderId(id);
        h.setApprovalStatus(status);
        h.setSignSubmitMode(mode);
        return h;
    }

    private static DocHeader pending(long id) {
        return doc(id, AppConstants.ApprovalStatus.PENDING, AppConstants.SignSubmitMode.INTERNAL);
    }

    private static TaskViewDto task(String assignee) {
        TaskViewDto t = new TaskViewDto();
        t.setAssignee(assignee);
        return t;
    }

    @Test
    void chiTiet_dungNguoiDuocGiao_khongPhanBietHoaThuong() {
        when(tasks.activeTasksByBusinessKey("DOC_HEADER:7")).thenReturn(List.of(task("other"), task("Demo.KTV.HN01")));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("demo.ktv.hn01");
            assertTrue(permission.canSign(pending(7)));
        }
    }

    @Test
    void chiTiet_nguoiKhac_false() {
        when(tasks.activeTasksByBusinessKey("DOC_HEADER:7")).thenReturn(List.of(task("demo.ketoan.hn")));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("demo.ktv.hn01");
            assertFalse(permission.canSign(pending(7)));
        }
    }

    @Test
    void khongPhaiChoDuyetTrongHeThong_khongGoiBpm() {
        assertFalse(permission.canSign(doc(1, AppConstants.ApprovalStatus.PENDING, AppConstants.SignSubmitMode.EXTERNAL)));
        assertFalse(permission.canSign(doc(2, AppConstants.ApprovalStatus.APPROVED, AppConstants.SignSubmitMode.INTERNAL)));
        assertFalse(permission.canSign(null));
        assertEquals(Set.of(), permission.signableIds(List.of(
                doc(3, AppConstants.ApprovalStatus.APPROVED, AppConstants.SignSubmitMode.INTERNAL))));
        verifyNoInteractions(engine, tasks);
    }

    @Test
    void bpmLoi_anNut_khongNemLoi() {
        when(tasks.activeTasksByBusinessKey(any())).thenThrow(new IllegalStateException("bpm down"));
        when(engine.signableOwnerIds(any(), any())).thenThrow(new IllegalStateException("bpm down"));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("demo.ktv.hn01");
            assertFalse(permission.canSign(pending(7)));
            assertEquals(Set.of(), permission.signableIds(List.of(pending(7))));
        }
    }

    @Test
    void danhSach_1LanGoiBpm_chiDongChoDuyetDuocGiao() {
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("demo.ktv.hn01");
            when(engine.signableOwnerIds("DOC_HEADER", "demo.ktv.hn01")).thenReturn(Set.of(7L, 9L));
            DocHeader approved = doc(9, AppConstants.ApprovalStatus.APPROVED, AppConstants.SignSubmitMode.INTERNAL);
            Set<Long> ids = permission.signableIds(List.of(pending(7), pending(8), approved));

            assertTrue(permission.canSign(pending(7), ids));
            assertFalse(permission.canSign(pending(8), ids));
            assertFalse(permission.canSign(approved, ids));
            assertFalse(permission.canSign(null, ids));
        }
    }

    @Test
    void nguoiDuocGiaoBuocDangMo_theoId() {
        when(tasks.activeTasksByBusinessKey("DOC_HEADER:2461")).thenReturn(List.of(task("Demo.KTV.HN02")));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("demo.ktv.hn02");
            assertTrue(permission.isAssignedSigner(2461L));
            core.when(CoreUtils::getUsername).thenReturn("demo.thukho.hn01");
            assertFalse(permission.isAssignedSigner(2461L));
        }
    }

    @Test
    void nguoiDuocGiao_bpmLoi_khongMoQuyen() {
        when(tasks.activeTasksByBusinessKey(any())).thenThrow(new IllegalStateException("bpm down"));
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("demo.ktv.hn02");
            assertFalse(permission.isAssignedSigner(2461L));
        }
    }

    @Test
    void daKy_theoDongDocSignatureCuaChinMinh() {
        when(signatures.existsByOwnerTableAndOwnerIdAndCreatedByIgnoreCase("DOC_HEADER", 7L, "demo.ktv.hn01")).thenReturn(true);
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("demo.ktv.hn01");
            assertTrue(permission.signedByCurrentUser(7L));
            assertFalse(permission.signedByCurrentUser(8L));
            assertFalse(permission.signedByCurrentUser(null));
        }
    }

    @Test
    void daKy_khongCoNguoiDungHoacLoiDoc_false() {
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn(" ");
            assertFalse(permission.signedByCurrentUser(7L));
            core.when(CoreUtils::getUsername).thenReturn("u");
            when(signatures.existsByOwnerTableAndOwnerIdAndCreatedByIgnoreCase("DOC_HEADER", 9L, "u"))
                    .thenThrow(new IllegalStateException("db"));
            assertFalse(permission.signedByCurrentUser(9L));
        }
    }
}
