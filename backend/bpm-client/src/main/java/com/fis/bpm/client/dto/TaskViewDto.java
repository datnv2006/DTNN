package com.fis.bpm.client.dto;

import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Mirrors bpm-service {@code com.fis.bpm.task.model.TaskView}.
 * Returned by the task-facade proxy.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
public class TaskViewDto {

    /**
     * Flowable task id.
     */
    private String taskId;

    /**
     * Task name (BPMN {@code userTask name}).
     */
    private String name;

    /**
     * BPMN {@code userTask id} (task definition key).
     */
    private String taskDefinitionKey;

    /**
     * Current assignee userId, or {@code null} if unclaimed (candidate pool).
     */
    private String assignee;

    /**
     * Owning process instance id.
     */
    private String processInstanceId;

    /**
     * Process definition id (version-specific) the task belongs to.
     */
    private String processDefinitionId;

    /**
     * Business key of the owning process instance, convention {@code {entityType}:{entityId}}.
     */
    private String businessKey;

    /**
     * Task creation time.
     */
    private OffsetDateTime createTime;

    /**
     * Task due date, if set.
     */
    private OffsetDateTime dueDate;

    /**
     * Candidate group ids for this task, when populated by the caller (e.g. by-business-key).
     */
    private List<String> candidateGroups;
}
