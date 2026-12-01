package com.fis.bpm.task.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.bpm.task.model.TaskSearchFilter;
import com.fis.bpm.task.model.TaskSearchResult;
import com.fis.bpm.task.model.TaskView;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.flowable.common.engine.api.FlowableException;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.engine.runtime.ProcessInstanceQuery;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * businessKey của trang task phải tra GỘP — trước 12/10 mỗi task 1 truy vấn {@code ACT_RU_EXECUTION} (N+1) trên trang
 * chủ "Việc của tôi". Đếm số lần {@code createProcessInstanceQuery()} để chốt hành vi.
 */
class TaskFacadeServiceImplBusinessKeyTest {

    private TaskService taskService;
    private RuntimeService runtimeService;
    private ProcessInstanceQuery instanceQuery;
    private TaskFacadeServiceImpl service;

    @BeforeEach
    void setUp() {
        taskService = mock(TaskService.class);
        runtimeService = mock(RuntimeService.class);
        instanceQuery = mock(ProcessInstanceQuery.class, RETURNS_SELF);
        when(runtimeService.createProcessInstanceQuery()).thenReturn(instanceQuery);
        service = new TaskFacadeServiceImpl(taskService, runtimeService);
    }

    private static Task task(String id, String processInstanceId) {
        Task t = mock(Task.class);
        when(t.getId()).thenReturn(id);
        when(t.getProcessInstanceId()).thenReturn(processInstanceId);
        return t;
    }

    private static ProcessInstance instance(String id, String businessKey) {
        ProcessInstance p = mock(ProcessInstance.class);
        when(p.getId()).thenReturn(id);
        when(p.getBusinessKey()).thenReturn(businessKey);
        return p;
    }

    private void pageIs(List<Task> tasks) {
        TaskQuery q = mock(TaskQuery.class, RETURNS_SELF);
        when(taskService.createTaskQuery()).thenReturn(q);
        when(q.count()).thenReturn((long) tasks.size());
        when(q.listPage(0, 10)).thenReturn(tasks);
    }

    @Test
    void searchTasks_traBusinessKeyMotLanChoCaTrang() {
        // 2 task cùng instance p1 (bước song song) + 1 task p2 + 1 task không có instance.
        List<Task> page = List.of(task("t1", "p1"), task("t2", "p1"), task("t3", "p2"), task("t4", null));
        pageIs(page);
        // Dựng mock TRƯỚC: tạo + stub mock bên trong thenReturn(...) là UnfinishedStubbingException.
        List<ProcessInstance> instances = List.of(instance("p1", "DOC_HEADER:535"), instance("p2", "REPORT_INSTANCE:56"));
        when(instanceQuery.list()).thenReturn(instances);

        TaskSearchResult r = service.searchTasks(TaskSearchFilter.builder().assignee("demo").build(), 0, 10);

        List<String> keys = r.getContent().stream().map(TaskView::getBusinessKey).toList();
        assertEquals("DOC_HEADER:535", keys.get(0));
        assertEquals("DOC_HEADER:535", keys.get(1));
        assertEquals("REPORT_INSTANCE:56", keys.get(2));
        assertNull(keys.get(3));
        verify(runtimeService, times(1)).createProcessInstanceQuery();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Set<String>> ids = ArgumentCaptor.forClass(Set.class);
        verify(instanceQuery).processInstanceIds(ids.capture());
        assertEquals(Set.of("p1", "p2"), ids.getValue());
    }

    @Test
    void resolveBusinessKeys_chiaLoDuoiTranInCuaOracle() {
        List<Task> tasks = new ArrayList<>();
        for (int i = 0; i < TaskFacadeServiceImpl.BUSINESS_KEY_BATCH + 1; i++) {
            tasks.add(task("t" + i, "p" + i));
        }
        when(instanceQuery.list()).thenReturn(List.of());

        service.resolveBusinessKeys(tasks);

        verify(runtimeService, times(2)).createProcessInstanceQuery();
        verify(instanceQuery, times(2)).processInstanceIds(anySet());
    }

    @Test
    void resolveBusinessKeys_engineLoi_traMapRong_khongNemTiep() {
        when(instanceQuery.list()).thenThrow(new FlowableException("db down"));

        List<Task> tasks = List.of(task("t1", "p1"));
        assertTrue(service.resolveBusinessKeys(tasks).isEmpty());
    }

    @Test
    void resolveBusinessKeys_khongCoInstance_khongGoiEngine() {
        List<Task> tasks = List.of(task("t1", null));
        assertTrue(service.resolveBusinessKeys(tasks).isEmpty());
        verify(runtimeService, times(0)).createProcessInstanceQuery();
    }
}
