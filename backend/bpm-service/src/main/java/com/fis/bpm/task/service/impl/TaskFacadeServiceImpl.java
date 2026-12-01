package com.fis.bpm.task.service.impl;

import com.fis.bpm.task.model.TaskSearchFilter;
import com.fis.bpm.task.model.TaskSearchResult;
import com.fis.bpm.task.model.TaskView;
import com.fis.bpm.task.service.TaskFacadeService;
import com.fis.core.exception.BadRequestException;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flowable.common.engine.api.FlowableException;
import org.flowable.common.engine.api.FlowableObjectNotFoundException;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.identitylink.api.IdentityLink;
import org.flowable.identitylink.api.IdentityLinkType;
import org.flowable.task.api.Task;
import org.flowable.task.api.TaskQuery;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link TaskFacadeService} implementation backed directly by Flowable's embedded
 * {@link TaskService}/{@link RuntimeService} — no REST hop. Mirrors
 * {@code com.fis.bpm.start.service.impl.WorkflowStartServiceImpl}.
 *
 * @author system
 * @since 2026-07-06
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TaskFacadeServiceImpl implements TaskFacadeService {
    private static final String TASK_ID_LABEL = "Task id";
    private static final String VAR_ATTACHMENTS = "attachments";


    /** Giá trị chuẩn của biến task-local {@code decision} — xem {@link #buildLocalVars}. */
    private static final String DECISION_APPROVE = "APPROVE";
    private static final String DECISION_REJECT = "REJECT";

    /** Cỡ lô {@code processInstanceIds(...)} — dưới trần 1000 phần tử của mệnh đề IN trên Oracle. */
    static final int BUSINESS_KEY_BATCH = 500;

    private final TaskService taskService;
    private final RuntimeService runtimeService;

    @NonNull
    @Override
    public TaskSearchResult searchTasks(@NonNull TaskSearchFilter filter, int page, int size) {
        if (size <= 0) {
            throw new BadRequestException("Page size must be > 0");
        }
        int safePage = Math.max(page, 0);

        TaskQuery query = buildQuery(filter);
        long total = query.count();
        // Re-build the query for listPage — Flowable's query builders are stateful/consumed
        // once executed, so count() and listPage() must run against independent instances.
        TaskQuery pageQuery = buildQuery(filter).orderByTaskCreateTime().desc();
        List<Task> tasks = pageQuery.listPage(safePage * size, size);

        // 1 truy vấn cho cả trang thay vì 1 truy vấn/task (trang chủ "Việc của tôi" gọi hàm này mỗi lần mở).
        Map<String, String> businessKeys = resolveBusinessKeys(tasks);
        List<TaskView> content = tasks.stream()
                .map(task -> toView(task, businessKeys.get(task.getProcessInstanceId())))
                .toList();

        return TaskSearchResult.builder()
                .content(content)
                .totalElements(total)
                .build();
    }

    @Nullable
    @Override
    public TaskView getTask(@NonNull String taskId) {
        requireText(taskId, TASK_ID_LABEL);
        Task task = taskService.createTaskQuery().taskId(taskId).singleResult();
        return task != null ? toView(task) : null;
    }

    @Nullable
    @Override
    public TaskView activeTaskByBusinessKey(@NonNull String businessKey) {
        // Tolerant với gateway song song (nhiều task active): lấy task đầu tiên. Caller cần đúng task
        // của user thì dùng activeTasksByBusinessKey. Dùng nội bộ (auto-pass/sync) chỉ cần 1 task bất kỳ.
        List<TaskView> tasks = activeTasksByBusinessKey(businessKey);
        return tasks.isEmpty() ? null : tasks.get(0);
    }

    @NonNull
    @Override
    public List<TaskView> activeTasksByBusinessKey(@NonNull String businessKey) {
        requireText(businessKey, "Business key");

        ProcessInstance instance = runtimeService.createProcessInstanceQuery()
                .processInstanceBusinessKey(businessKey)
                .active()
                .singleResult();
        if (instance == null) {
            return Collections.emptyList();
        }

        List<Task> tasks = taskService.createTaskQuery()
                .processInstanceId(instance.getId())
                .active()
                .list();
        return tasks.stream()
                .map(task -> {
                    // Mọi task ở đây cùng instance vừa tra ⇒ đã biết businessKey, không hỏi lại DB.
                    TaskView view = toView(task, instance.getBusinessKey());
                    view.setCandidateGroups(candidateGroups(task.getId()));
                    return view;
                })
                .toList();
    }

    @NonNull
    @Override
    public List<String> candidateGroups(@NonNull String taskId) {
        requireText(taskId, TASK_ID_LABEL);
        try {
            List<IdentityLink> links = taskService.getIdentityLinksForTask(taskId);
            if (CollectionUtils.isEmpty(links)) {
                return Collections.emptyList();
            }
            return links.stream()
                    .filter(link -> IdentityLinkType.CANDIDATE.equals(link.getType()))
                    .map(IdentityLink::getGroupId)
                    .filter(StringUtils::hasText)
                    .distinct()
                    .toList();
        } catch (FlowableException ex) {
            log.warn("candidateGroups lookup failed for taskId='{}': {}", taskId, ex.getMessage());
            return Collections.emptyList();
        }
    }

    @Override
    public void claim(@NonNull String taskId, @NonNull String userId) {
        requireText(taskId, TASK_ID_LABEL);
        requireText(userId, "User id");
        try {
            taskService.claim(taskId, userId);
        } catch (FlowableObjectNotFoundException ex) {
            log.warn("Claim failed, task not found taskId='{}': {}", taskId, ex.getMessage());
            throw new BadRequestException("Không tìm thấy task: " + taskId, ex);
        } catch (FlowableException ex) {
            log.warn("Claim failed taskId='{}' userId='{}': {}", taskId, userId, ex.getMessage());
            throw new BadRequestException("Claim task thất bại: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void complete(@NonNull String taskId, @Nullable Map<String, Object> variables) {
        requireText(taskId, TASK_ID_LABEL);
        Map<String, Object> vars = variables != null ? variables : Collections.emptyMap();
        try {
            Map<String, Object> localVars = buildLocalVars(vars);
            // 'attachments' là thứ DUY NHẤT bị gỡ khỏi biến process. 'approved'/'rejectReason' thì
            // GIỮ NGUYÊN: gateway cần 'approved' để định tuyến, và lịch sử biến process đang trả cả
            // hai ra cho FE — gỡ đi là đổi dữ liệu trả về mà không ai yêu cầu.
            Map<String, Object> globalVars = vars;
            if (vars.get(VAR_ATTACHMENTS) != null) {
                globalVars = new HashMap<>(vars);
                globalVars.remove(VAR_ATTACHMENTS);
            }
            if (!localVars.isEmpty()) {
                taskService.setVariablesLocal(taskId, localVars);
            }
            taskService.complete(taskId, globalVars);
        } catch (FlowableObjectNotFoundException ex) {
            log.warn("Complete failed, task not found taskId='{}': {}", taskId, ex.getMessage());
            throw new BadRequestException("Không tìm thấy task: " + taskId, ex);
        } catch (FlowableException ex) {
            log.warn("Complete failed taskId='{}': {}", taskId, ex.getMessage());
            throw new BadRequestException("Complete task thất bại: " + ex.getMessage(), ex);
        }
    }

    /**
     * Dựng bộ biến ghi theo <b>TỪNG task</b> (local scope) trước khi complete.
     *
     * <p>Phải là local chứ không dựa vào biến process: biến process bị ghi đè ở mỗi lần complete,
     * nên đọc lại lịch sử sẽ thấy quyết định của bước cuối lan ngược lên mọi bước trước.</p>
     *
     * <p><b>Hai bộ tên gọi cho cùng một việc.</b> Gateway trong BPMN định tuyến bằng
     * {@code ${approved == true}} nên bên gọi gửi {@code approved} / {@code rejectReason}; còn view
     * lịch sử đọc {@code decision} / {@code comment}. Quy đổi ở đây để bên gọi chỉ phải nhớ MỘT bộ
     * tên — bắt gửi cả hai bộ thì sớm muộn có chỗ quên một bộ, và cái quên đó không nổ ở đâu cả:
     * biến của Flowable không có schema, gõ sai tên chỉ là biến không tồn tại. Bên gọi vẫn được gửi
     * thẳng {@code decision} / {@code comment}, và giá trị đó <b>đè</b> phần quy đổi.</p>
     *
     * <p>Phép thử {@link Boolean#TRUE}{@code .equals} cố ý trùng khít ngữ nghĩa của
     * {@code ${approved == true}}: chuỗi {@code "true"} không phải {@code Boolean} nên gateway rẽ
     * nhánh từ chối — lịch sử phải ghi {@code REJECT} cho khớp đường đi thật, chứ "hiểu ý" thành
     * {@code APPROVE} là lịch sử nói một đằng luồng chạy một nẻo.</p>
     *
     * <p>Để <b>package-private</b> thay vì private: đây là logic thuần, test gọi thẳng được mà không
     * cần engine, CSDL hay mock framework — cùng lối với
     * {@code WorkflowDeployServiceImpl#rejectKeyTakenByAnotherProcess}.</p>
     */
    static Map<String, Object> buildLocalVars(Map<String, Object> vars) {
        Map<String, Object> local = new HashMap<>();

        Object decision = vars.get("decision");
        if (decision == null && vars.get("approved") != null) {
            decision = Boolean.TRUE.equals(vars.get("approved")) ? DECISION_APPROVE : DECISION_REJECT;
        }
        if (decision != null) {
            local.put("decision", decision);
        }

        Object comment = vars.get("comment");
        if (comment == null) {
            comment = vars.get("rejectReason");
        }
        if (comment != null) {
            local.put("comment", comment);
        }

        // Tệp đính kèm lúc duyệt (chuỗi DOCUMENT_ID nối bằng dấu phẩy): CHỈ local — gateway không
        // dùng tới, mà để global thì mỗi lần complete lại ghi đè, bước sau nuốt mất đính kèm của
        // bước trước (đúng lỗi mà decision/comment đã gặp).
        if (vars.get(VAR_ATTACHMENTS) != null) {
            local.put(VAR_ATTACHMENTS, vars.get(VAR_ATTACHMENTS));
        }
        return local;
    }

    // region Internals

    private TaskQuery buildQuery(TaskSearchFilter filter) {
        TaskQuery query = taskService.createTaskQuery();
        if (filter == null) {
            return query;
        }
        if (StringUtils.hasText(filter.getAssignee())) {
            query.taskAssignee(filter.getAssignee());
        }
        if (StringUtils.hasText(filter.getCandidateUser())) {
            query.taskCandidateUser(filter.getCandidateUser());
        }
        if (!CollectionUtils.isEmpty(filter.getCandidateGroups())) {
            query.taskCandidateGroupIn(filter.getCandidateGroups());
        }
        if (StringUtils.hasText(filter.getBusinessKey())) {
            query.processInstanceBusinessKey(filter.getBusinessKey());
        }
        return query;
    }

    private TaskView toView(Task task) {
        return toView(task, resolveBusinessKey(task));
    }

    private TaskView toView(Task task, @Nullable String businessKey) {
        return TaskView.builder()
                .taskId(task.getId())
                .name(task.getName())
                .taskDefinitionKey(task.getTaskDefinitionKey())
                .assignee(task.getAssignee())
                .processInstanceId(task.getProcessInstanceId())
                .processDefinitionId(task.getProcessDefinitionId())
                .businessKey(businessKey)
                .createTime(toOffsetDateTime(task.getCreateTime()))
                .dueDate(toOffsetDateTime(task.getDueDate()))
                .build();
    }

    /**
     * businessKey của nhiều task trong ÍT truy vấn nhất: gom {@code processInstanceId} rồi
     * {@code processInstanceIds(...)} theo lô {@value #BUSINESS_KEY_BATCH} (Oracle chặn IN quá 1000 phần tử).
     * Lỗi engine ⇒ map rỗng (task vẫn trả về, businessKey null) — cùng cách xử lý với {@link #resolveBusinessKey}.
     */
    Map<String, String> resolveBusinessKeys(List<Task> tasks) {
        List<String> ids = tasks.stream()
                .map(Task::getProcessInstanceId)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        Map<String, String> keys = new HashMap<>();
        for (int from = 0; from < ids.size(); from += BUSINESS_KEY_BATCH) {
            Set<String> batch = new HashSet<>(ids.subList(from, Math.min(from + BUSINESS_KEY_BATCH, ids.size())));
            try {
                for (ProcessInstance instance : runtimeService.createProcessInstanceQuery()
                        .processInstanceIds(batch).list()) {
                    if (instance.getBusinessKey() != null) {
                        keys.put(instance.getId(), instance.getBusinessKey());
                    }
                }
            } catch (FlowableException ex) {
                log.warn("businessKey batch resolution failed for {} process instances: {}", batch.size(),
                        ex.getMessage());
            }
        }
        return keys;
    }

    /**
     * {@link Task} does not expose businessKey directly — resolve via the owning process
     * instance. Degrades to {@code null} rather than failing the whole task view.
     */
    @Nullable
    private String resolveBusinessKey(Task task) {
        if (!StringUtils.hasText(task.getProcessInstanceId())) {
            return null;
        }
        try {
            ProcessInstance instance = runtimeService.createProcessInstanceQuery()
                    .processInstanceId(task.getProcessInstanceId())
                    .singleResult();
            return instance != null ? instance.getBusinessKey() : null;
        } catch (FlowableException ex) {
            log.warn("businessKey resolution failed for taskId='{}' processInstanceId='{}': {}",
                    task.getId(), task.getProcessInstanceId(), ex.getMessage());
            return null;
        }
    }

    private static void requireText(String value, String fieldLabel) {
        if (!StringUtils.hasText(value)) {
            throw new BadRequestException(fieldLabel + " must not be empty");
        }
    }

    @Nullable
    private static OffsetDateTime toOffsetDateTime(@Nullable java.util.Date date) {
        if (date == null) {
            return null;
        }
        return date.toInstant().atZone(ZoneId.systemDefault()).toOffsetDateTime();
    }

    // endregion
}
