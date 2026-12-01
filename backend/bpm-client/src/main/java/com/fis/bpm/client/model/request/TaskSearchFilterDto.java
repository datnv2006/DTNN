package com.fis.bpm.client.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Mirrors bpm-service {@code com.fis.bpm.task.model.TaskSearchFilter}.
 * Filter criteria for the task-facade proxy's search method.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskSearchFilterDto {

    /**
     * Only tasks currently assigned to this userId.
     */
    private String assignee;

    /**
     * Only tasks where this userId is a candidate (candidate-user or candidate-group membership).
     */
    private String candidateUser;

    /**
     * Only tasks where the candidate group is one of these group ids.
     */
    private List<String> candidateGroups;

    /**
     * Only tasks belonging to the process instance with this businessKey.
     */
    private String businessKey;
}
