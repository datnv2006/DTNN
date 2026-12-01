package com.fis.approval.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.resolve.ApproverResolver;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.core.helper.MessageHelper;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Bước song song: giao từng task chưa có người; vai nhiều người giữ thì chặn, không gán bừa. */
class TaskAssignerTest {

    private final TaskFacadeService tasks = mock(TaskFacadeService.class);
    private final ApproverResolver resolver = mock(ApproverResolver.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final TaskAssigner assigner = new TaskAssigner(tasks, resolver, messages);
    private final ApprovalTarget target = ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(7L)
            .processKey("NHAP_X").orgId(16L).build();

    TaskAssignerTest() {
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
    }

    private static TaskViewDto task(String id, String key, String assignee) {
        TaskViewDto t = new TaskViewDto();
        t.setTaskId(id);
        t.setTaskDefinitionKey(key);
        t.setName(key);
        t.setAssignee(assignee);
        return t;
    }

    @Test
    void giaoMoiTaskSongSongChuaCoNguoi_boQuaTaskDaGiao() {
        when(tasks.activeTasksByBusinessKey("DOC_HEADER:7")).thenReturn(List.of(
                task("t1", "benGiao", null), task("t2", "benNhan", null), task("t3", "daGiao", "ai.do")));
        when(resolver.resolve(target, "benGiao", "benGiao"))
                .thenReturn(new ApproverResolver.Assignment("benGiao", "benGiao", "a", null, List.of("a")));
        when(resolver.resolve(target, "benNhan", "benNhan"))
                .thenReturn(new ApproverResolver.Assignment("benNhan", "benNhan", null, "g", List.of("b")));

        var assigned = assigner.assignOpen(target);

        assertThat(assigned).extracting(a -> a.assignee()).containsExactly("a", "b");
        verify(tasks).claim("t1", "a");
        verify(tasks).claim("t2", "b");
        verify(tasks, never()).claim(eq("t3"), anyString());
    }

    @Test
    void vaiNhieuNguoiGiu_thiChan() {
        when(tasks.activeTasksByBusinessKey("DOC_HEADER:7")).thenReturn(List.of(task("t1", "k", null)));
        when(resolver.resolve(target, "k", "k"))
                .thenReturn(new ApproverResolver.Assignment("k", "k", null, "g", List.of("a", "b")));
        assertThatThrownBy(() -> assigner.assignOpen(target)).hasMessage("approval.roleScopeAmbiguous");
        verify(tasks, never()).claim(anyString(), anyString());
    }
}
