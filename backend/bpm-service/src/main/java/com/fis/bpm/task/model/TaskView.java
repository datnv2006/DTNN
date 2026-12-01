package com.fis.bpm.task.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Engine-level view of a Flowable {@code Task} — returned by the task facade
 * ({@code /bpm/task/*}). Entity-agnostic: carries only what the engine knows
 * (no business enrichment such as {@code entityType}/{@code entityId}, which is
 * derived by {@code business-service} from {@link #businessKey}).
 * See phase-06-cosign-task-facade.md.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskView {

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
     * Candidate group ids for this task (from BPMN {@code candidateGroups}), only populated
     * when explicitly requested (see {@code TaskFacadeService#candidateGroups}) or by
     * {@code by-business-key}-style callers that need it eagerly. {@code null} when not fetched.
     */
    private List<String> candidateGroups;
}
