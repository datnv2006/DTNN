package com.fis.bpm.client.service;

import com.fis.bpm.client.dto.TaskSearchResultDto;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.model.request.TaskSearchFilterDto;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;

import java.util.List;
import java.util.Map;

/**
 * Thin proxy SDK for bpm-service's internal task-facade ({@code /bpm/task/*}).
 * Calls bpm-service's own endpoints (NOT {@code /engine-rest}) — the engine work happens
 * in-JVM inside bpm-service, this is only the HTTP hop between business-service and
 * bpm-service. This is the engine layer for the co-sign feature (phase-06a) — no consensus
 * gate, no permission derivation; callers must enforce those before calling
 * {@link #complete}. See phase-06-cosign-task-facade.md.
 *
 * @author system
 * @since 2026-07-06
 */
public interface TaskFacadeService {

    /**
     * Search tasks matching the given filter, paged.
     *
     * @param filter filter criteria (all fields optional, AND-combined) (nullable)
     * @param page   0-based page number
     * @param size   page size (must be &gt; 0)
     * @return page of matching tasks + total count
     */
    @NonNull
    TaskSearchResultDto searchTasks(@Nullable TaskSearchFilterDto filter, int page, int size);

    /**
     * Get a single task by id.
     *
     * @param taskId task id (not null/blank)
     * @return the task view, or {@code null} if no such task exists
     */
    @Nullable
    TaskViewDto getTask(@NonNull String taskId);

    /**
     * Resolve the current active user task of the process instance identified by businessKey.
     *
     * @param businessKey business key, convention {@code {entityType}:{entityId}} (not null/blank)
     * @return the active task view (with {@code candidateGroups} populated), or {@code null} if
     * no active instance/task exists for this businessKey
     */
    @Nullable
    TaskViewDto activeTaskByBusinessKey(@NonNull String businessKey);

    /**
     * List ALL active user tasks of the instance identified by businessKey (parallel-safe). Caller
     * picks the one belonging to the current user.
     *
     * @param businessKey business key, convention {@code {entityType}:{entityId}} (not null/blank)
     * @return active task views (empty if none)
     */
    @NonNull
    List<TaskViewDto> activeTasksByBusinessKey(@NonNull String businessKey);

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
     * @throws org.springframework.web.client.RestClientException mapped domain exception on 4xx/5xx
     *                                                            (e.g. already claimed -> BadRequestException)
     */
    void claim(@NonNull String taskId, @NonNull String userId);

    /**
     * Complete a task with the given process variables. <b>No gate is applied here</b> —
     * callers must perform any consensus/permission checks before calling.
     *
     * @param taskId    task id (not null/blank)
     * @param variables process variables to set on completion (nullable)
     * @throws org.springframework.web.client.RestClientException mapped domain exception on 4xx/5xx
     *                                                            (e.g. task not found -> BadRequestException)
     */
    void complete(@NonNull String taskId, @Nullable Map<String, Object> variables);
}
