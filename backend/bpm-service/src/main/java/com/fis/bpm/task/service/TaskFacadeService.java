package com.fis.bpm.task.service;

import com.fis.bpm.task.model.TaskSearchFilter;
import com.fis.bpm.task.model.TaskSearchResult;
import com.fis.bpm.task.model.TaskView;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;

import java.util.List;
import java.util.Map;

/**
 * In-JVM engine facade over Flowable's {@link org.flowable.engine.TaskService} — query,
 * claim and complete user tasks. No REST hop, no business-domain knowledge (entity-agnostic,
 * engine-focused only), mirroring {@code com.fis.bpm.start.service.WorkflowStartService}.
 *
 * <p>This is the engine layer for the co-sign feature (phase-06a). The consensus gate
 * (required-opinion-pending / disagree checks) and {@code WF_OPINION} bookkeeping live one
 * layer up in {@code business-service} (phase-06b) — {@link #complete} here performs a raw,
 * ungated engine complete.</p>
 *
 * @author system
 * @since 2026-07-06
 */
public interface TaskFacadeService {

    /**
     * Search tasks matching the given filter, paged.
     *
     * @param filter filter criteria (all fields optional, AND-combined) (not null)
     * @param page   0-based page number
     * @param size   page size (must be &gt; 0)
     * @return page of matching tasks + total count
     */
    @NonNull
    TaskSearchResult searchTasks(@NonNull TaskSearchFilter filter, int page, int size);

    /**
     * Get a single task by id.
     *
     * @param taskId task id (not null/blank)
     * @return the task view, or {@code null} if no such task exists (already completed tasks
     * are not visible here — this is a runtime-only lookup)
     */
    @Nullable
    TaskView getTask(@NonNull String taskId);

    /**
     * Resolve the current active user task of the process instance identified by businessKey.
     *
     * @param businessKey business key, convention {@code {entityType}:{entityId}} (not null/blank)
     * @return the active task view (with {@code candidateGroups} populated), or {@code null} if
     * no active instance/task exists for this businessKey
     */
    @Nullable
    TaskView activeTaskByBusinessKey(@NonNull String businessKey);

    /**
     * List ALL active user tasks of the process instance identified by businessKey. Unlike
     * {@link #activeTaskByBusinessKey} this tolerates parallel gateways (multiple active tasks at
     * once); the caller (BFF) picks the one belonging to the current user.
     *
     * @param businessKey business key, convention {@code {entityType}:{entityId}} (not null/blank)
     * @return active task views (with {@code candidateGroups} populated); empty if none
     */
    @NonNull
    List<TaskView> activeTasksByBusinessKey(@NonNull String businessKey);

    /**
     * List candidate group ids configured on a task (from BPMN {@code candidateGroups}).
     *
     * @param taskId task id (not null/blank)
     * @return candidate group ids (empty list if none or task not found)
     */
    @NonNull
    List<String> candidateGroups(@NonNull String taskId);

    /**
     * Claim a task for a user (sets {@code assignee}).
     *
     * @param taskId task id (not null/blank)
     * @param userId userId to assign (not null/blank)
     * @throws com.fis.core.exception.BadRequestException when the engine rejects the claim
     *                                                     (e.g. task already claimed by someone else, or task not found)
     */
    void claim(@NonNull String taskId, @NonNull String userId);

    /**
     * Complete a task with the given process variables. <b>No gate is applied here</b> —
     * callers (business-service) must perform any consensus/permission checks before calling.
     *
     * @param taskId    task id (not null/blank)
     * @param variables process variables to set on completion (nullable)
     * @throws com.fis.core.exception.BadRequestException when the engine rejects the complete
     *                                                     (e.g. task not found or already completed)
     */
    void complete(@NonNull String taskId, @Nullable Map<String, Object> variables);
}
