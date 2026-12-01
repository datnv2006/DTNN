package com.fis.approval.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.model.AssignedTask;
import com.fis.approval.resolve.InitiatorStepFinder;
import com.fis.approval.store.SignatureStore;
import com.fis.bpm.client.dto.InstanceStateDto;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
import com.fis.bpm.client.service.WorkflowStartService;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Chân người lập ký trước: chỉ khi bật, chưa ký chân nào trong vòng này; bước được tự hoàn tất CHỈ khi có dấu biến instance
 * do máy chủ đặt (không tin dòng DOC_SIGNATURE — ghi được qua API lưu chứng từ).
 */
class InitiatorPresignTest {

    private final InitiatorStepFinder finder = mock(InitiatorStepFinder.class);
    private final SignatureStore store = mock(SignatureStore.class);
    private final WorkflowReadFacadeService read = mock(WorkflowReadFacadeService.class);
    private final WorkflowStartService startService = mock(WorkflowStartService.class);
    private final InitiatorPresign presign = new InitiatorPresign(finder, store, read, startService);

    private final OffsetDateTime started = OffsetDateTime.parse("2026-11-02T08:00:00Z");
    private final ApprovalTarget on = ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(3781L).processKey("P")
            .initiatorPresign(true).build();

    InitiatorPresignTest() {
        InstanceStateDto state = new InstanceStateDto();
        state.setStartTime(started);
        state.setCompletedActivityIds(List.of("start", "lap"));
        when(read.instanceState("pi-1")).thenReturn(state);
    }

    private static TaskViewDto open(String key, String assignee) {
        TaskViewDto t = new TaskViewDto();
        t.setTaskId("t-" + key);
        t.setTaskDefinitionKey(key);
        t.setAssignee(assignee);
        t.setProcessInstanceId("pi-1");
        return t;
    }

    private LocalDateTime roundStart() {
        return started.atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime().minus(InitiatorPresign.CLOCK_SKEW);
    }

    @Test
    void pending_timChanBoQuaBuocDangMoVaBuocDaXong_tuMocVongDuyet() {
        InitiatorStepFinder.Step tdk = new InitiatorStepFinder.Step("tdk", "TRƯỞNG/PHÓ TRƯỞNG ĐIỂM KHO");
        when(finder.firstStepOf(eq(on), eq("tdk.a"), any())).thenReturn(tdk);

        assertThat(presign.pending(on, "tdk.a", List.of(open("thuKho", "thukho.a")))).isEqualTo(tdk);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<String>> excluded = ArgumentCaptor.forClass(Set.class);
        verify(finder).firstStepOf(eq(on), eq("tdk.a"), excluded.capture());
        assertThat(excluded.getValue()).containsExactlyInAnyOrder("thuKho", "start", "lap");
        verify(store).signedSince("DOC_HEADER", 3781L, null, "tdk.a", roundStart());
    }

    @Test
    void pending_daKyMotChanTrongVongNay_khongKyTruocThem() {
        when(store.signedSince(eq("DOC_HEADER"), eq(3781L), isNull(), eq("tdk.a"), any())).thenReturn(true);

        assertThat(presign.pending(on, "tdk.a", List.of(open("thuKho", "thukho.a")))).isNull();
        verify(finder, never()).firstStepOf(any(), anyString(), any());
    }

    @Test
    void pending_dangCoBuocMoCuaChinhHo_hoacChuaBat_traNull() {
        assertThat(presign.pending(on, "THUKHO.A", List.of(open("thuKho", "thukho.a")))).isNull();
        ApprovalTarget off = on.toBuilder().initiatorPresign(false).build();
        assertThat(presign.pending(off, "tdk.a", List.of(open("thuKho", "thukho.a")))).isNull();
        verify(read, never()).instanceState(anyString());
    }

    @Test
    void pending_bpmTraTrangThaiThieu_khongLoaiDuocChanDaXong_khongKyTruoc() {
        InstanceStateDto degraded = new InstanceStateDto();
        degraded.setStartTime(started);
        degraded.setDegraded(true);
        when(read.instanceState("pi-1")).thenReturn(degraded);

        assertThat(presign.pending(on, "tdk.a", List.of(open("thuKho", "thukho.a")))).isNull();
        verify(finder, never()).firstStepOf(any(), anyString(), any());
    }

    @Test
    void pending_bpmLoi_traNull_khongNem() {
        when(read.instanceState("pi-1")).thenThrow(new IllegalStateException("bpm down"));

        assertThat(presign.pending(on, "tdk.a", List.of(open("thuKho", "thukho.a")))).isNull();
    }

    @Test
    void presigned_chiBuocCoDauDungNguoiNhan_khongDoDongKy() {
        AssignedTask tdk = new AssignedTask("t9", "tdk", "TDK", "tdk.a");
        AssignedTask ktv = new AssignedTask("t8", "ktv", "KTV", "ktv.1");
        when(startService.variables("pi-1", "presigned_"))
                .thenReturn(Map.of("presigned_tdk", "TDK.A", "presigned_ktv", "nguoi.khac"));

        assertThat(presign.presigned(on, List.of(tdk, ktv), List.of(open("tdk", "tdk.a")))).containsExactly(tdk);
        verify(store, never()).signedSince(any(), any(), any(), any(), any());
    }

    @Test
    void presigned_dongKyGiaKhongCoDau_khongTuHoanTat() {
        // review 02/11 H1: client ghi dòng SIGNED qua API lưu chứng từ — không có dấu biến instance thì không tính.
        when(store.signedSince(any(), any(), any(), any(), any())).thenReturn(true);
        when(startService.variables("pi-1", "presigned_")).thenReturn(Map.of());

        assertThat(presign.presigned(on, List.of(new AssignedTask("t9", "tdk", "TDK", "tdk.a")),
                List.of(open("tdk", "tdk.a")))).isEmpty();
    }

    @Test
    void presigned_bpmLoi_khongTuHoanTat_khongNem() {
        when(startService.variables(anyString(), anyString())).thenThrow(new IllegalStateException("bpm down"));

        assertThat(presign.presigned(on, List.of(new AssignedTask("t9", "tdk", "TDK", "tdk.a")),
                List.of(open("tdk", "tdk.a")))).isEmpty();
    }

    @Test
    void pending_daCoDauKyTruocCuaNguoiNay_khongKyThem() {
        when(startService.variables("pi-1", "presigned_")).thenReturn(Map.of("presigned_tdk", "tdk.a"));

        assertThat(presign.pending(on, "tdk.a", List.of(open("thuKho", "thukho.a")))).isNull();
        verify(finder, never()).firstStepOf(any(), anyString(), any());
    }

    @Test
    void mark_datBienTheoKhoaBuoc() {
        presign.mark(List.of(open("thuKho", "thukho.a")), "tdk", "tdk.a");

        verify(startService).setVariables("pi-1", Map.of("presigned_tdk", "tdk.a"));
    }
}
