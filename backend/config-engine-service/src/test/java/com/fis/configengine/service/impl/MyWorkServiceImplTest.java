package com.fis.configengine.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.bpm.client.dto.TaskSearchResultDto;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.model.request.TaskSearchFilterDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.configengine.dto.MyWorkDto;
import com.fis.configengine.dto.MyWorkItemDto;
import com.fis.configengine.repository.MyWorkJdbcRepository;
import com.fis.configengine.repository.MyWorkJdbcRepository.SignedPage;
import com.fis.configengine.repository.MyWorkJdbcRepository.SignedRow;
import com.fis.configengine.service.UserDirectory;
import com.fis.configengine.service.UserDirectory.UserProfile;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MyWorkServiceImplTest {

    private static final String USER = "demo.thukho.hn01";

    private TaskFacadeService tasks;
    private MyWorkJdbcRepository repo;
    private UserDirectory users;
    private MyWorkServiceImpl service;

    @BeforeEach
    void setUp() {
        tasks = mock(TaskFacadeService.class);
        repo = mock(MyWorkJdbcRepository.class);
        users = mock(UserDirectory.class);
        service = new MyWorkServiceImpl(tasks, repo, users);
        when(users.currentUsername()).thenReturn(USER);
        when(users.findByUsername(USER)).thenReturn(Optional.of(
                new UserProfile(USER, "Nguyễn Văn A", "Thủ kho", 6L, "Chi cục DTNN Hà Nội", 9L)));
        when(repo.findDocs(any())).thenReturn(Map.of());
        when(repo.findReports(any())).thenReturn(Map.of());
        when(repo.findSignedBy(any(), any(), anyInt())).thenReturn(new SignedPage(List.of(), 0));
        tasksAre();
    }

    private void tasksAre(TaskViewDto... list) {
        TaskSearchResultDto r = new TaskSearchResultDto();
        r.setContent(List.of(list));
        r.setTotalElements(list.length);
        when(tasks.searchTasks(any(), eq(0), anyInt())).thenReturn(r);
    }

    private static TaskViewDto task(String businessKey, String name, OffsetDateTime created, OffsetDateTime due) {
        TaskViewDto t = new TaskViewDto();
        t.setBusinessKey(businessKey);
        t.setName(name);
        t.setCreateTime(created);
        t.setDueDate(due);
        t.setAssignee(USER);
        return t;
    }

    private static MyWorkItemDto doc(long id, String no) {
        return MyWorkItemDto.builder().ownerTable("DOC_HEADER").ownerId(id).code(no).typeName("Phiếu nhập kho")
                .direction("IMPORT").build();
    }

    @Test
    void choDuyet_gomChungTuVaBaoCao_moiNhatTruoc_boKhoaLaVaHoSoDaXoa() {
        OffsetDateTime now = OffsetDateTime.now();
        tasksAre(
                task("DOC_HEADER:535", "Thủ kho ký", now.minusDays(2), null),
                task("REPORT_INSTANCE:12", "Lãnh đạo duyệt", now.minusHours(1), null),
                task("PRESERVATION_BOOK:3", "Không thuộc màn này", now, null),
                task("DOC_HEADER:abc", "businessKey hỏng", now, null),
                task("DOC_HEADER:999", "Hồ sơ đã xoá", now, null));
        when(repo.findDocs(Set.of(535L, 999L))).thenReturn(Map.of(535L, doc(535, "PNK-018")));
        when(repo.findReports(Set.of(12L))).thenReturn(Map.of(12L, MyWorkItemDto.builder()
                .ownerTable("REPORT_INSTANCE").ownerId(12L).code("BC-01").reportConfigCode("BC_CL").build()));

        MyWorkDto out = service.summary(null);

        assertEquals(2, out.getPendingCount());
        assertEquals(List.of(12L, 535L), out.getPending().stream().map(MyWorkItemDto::getOwnerId).toList());
        assertEquals("Lãnh đạo duyệt", out.getPending().get(0).getStepName());
        assertEquals("BC_CL", out.getPending().get(0).getReportConfigCode());
        assertEquals("Chi cục DTNN Hà Nội", out.getOrgUnitName());

        ArgumentCaptor<TaskSearchFilterDto> filter = ArgumentCaptor.forClass(TaskSearchFilterDto.class);
        verify(tasks).searchTasks(filter.capture(), eq(0), eq(MyWorkServiceImpl.PENDING_LIMIT));
        assertEquals(USER, filter.getValue().getAssignee());
    }

    @Test
    void sapHetHan_khiQuaHanHoacConDuoi24Gio() {
        OffsetDateTime now = OffsetDateTime.now();
        tasksAre(
                task("DOC_HEADER:1", "a", now, now.plusHours(3)),
                task("DOC_HEADER:2", "b", now, now.minusDays(1)),
                task("DOC_HEADER:3", "c", now, now.plusDays(3)),
                task("DOC_HEADER:4", "d", now, null));
        when(repo.findDocs(any())).thenReturn(Map.of(1L, doc(1, "1"), 2L, doc(2, "2"), 3L, doc(3, "3"),
                4L, doc(4, "4")));

        MyWorkDto out = service.summary(null);

        assertEquals(2, out.getDueSoonCount());
        assertEquals(4, out.getPendingCount());
    }

    @Test
    void daThucHien_moiHoSoMotThe_tongSoLayTuSql() {
        LocalDateTime t = LocalDateTime.now();
        when(repo.findSignedBy(eq(USER), any(), eq(MyWorkServiceImpl.DONE_LIMIT))).thenReturn(new SignedPage(List.of(
                new SignedRow("DOC_HEADER", 535L, "REJECTED", t.minusHours(1)),
                new SignedRow("DOC_HEADER", 535L, "SIGNED", t.minusDays(1)),
                new SignedRow("DOC_HEADER", 7L, "SIGNED", t.minusDays(2))), 63));
        when(repo.findDocs(Set.of(535L, 7L))).thenReturn(Map.of(535L, doc(535, "PNK-018")));

        MyWorkDto out = service.summary(7);

        // Danh sách cắt 50 nhưng KPI là tổng số hồ sơ thật trong khoảng (SQL đếm trước khi cắt).
        assertEquals(63, out.getDoneCount());
        assertEquals(1, out.getDone().size());
        MyWorkItemDto item = out.getDone().get(0);
        assertEquals("REJECTED", item.getSignResult());
        assertEquals(t.minusHours(1), item.getActionAt());
        assertNull(item.getStepName());
        assertFalse(item.isDueSoon());
    }

    @Test
    void soNgay_macDinh7_kepTrong1Den90() {
        assertEquals(MyWorkServiceImpl.DEFAULT_DONE_DAYS, service.summary(null).getDoneDays());
        assertEquals(1, service.summary(0).getDoneDays());
        assertEquals(MyWorkServiceImpl.MAX_DONE_DAYS, service.summary(365).getDoneDays());
        assertEquals(30, service.summary(30).getDoneDays());
    }

    @Test
    void bpmLoi_vanTraNhomDaThucHien_vaBaoNhomChoDuyetKhongTaiDuoc() {
        doThrow(new IllegalStateException("bpm-service down")).when(tasks).searchTasks(any(), anyInt(), anyInt());
        when(repo.findSignedBy(eq(USER), any(), anyInt())).thenReturn(new SignedPage(List.of(
                new SignedRow("DOC_HEADER", 7L, "SIGNED", LocalDateTime.now())), 1));
        when(repo.findDocs(Set.of(7L))).thenReturn(Map.of(7L, doc(7, "PNK-007")));

        MyWorkDto out = service.summary(null);

        assertTrue(out.isPendingUnavailable());
        assertEquals(0, out.getPendingCount());
        assertEquals(1, out.getDone().size());
    }

    @Test
    void khongCoNguoiDangNhap_traRong_khongGoiBpm() {
        when(users.currentUsername()).thenReturn(null);

        MyWorkDto out = service.summary(null);

        assertTrue(out.getPending().isEmpty());
        assertTrue(out.getDone().isEmpty());
        assertFalse(out.isPendingUnavailable());
        verify(tasks, never()).searchTasks(any(), anyInt(), anyInt());
    }
}
