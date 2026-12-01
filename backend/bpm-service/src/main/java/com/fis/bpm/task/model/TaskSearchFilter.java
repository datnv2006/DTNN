package com.fis.bpm.task.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Filter criteria for {@code POST /bpm/task/search}. Every field is optional and
 * combined with AND semantics by {@link org.flowable.task.api.TaskQuery}.
 * See phase-06-cosign-task-facade.md.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskSearchFilter {

    /**
     * Only tasks currently assigned to this userId.
     */
    private String assignee;

    /**
     * Only tasks where this userId is a candidate (via candidate-user or candidate-group
     * membership — {@code taskCandidateUser} in Flowable resolves both).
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
