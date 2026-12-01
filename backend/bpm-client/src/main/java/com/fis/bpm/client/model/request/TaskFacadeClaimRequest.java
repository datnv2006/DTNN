package com.fis.bpm.client.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for the task-facade proxy claim method — mirrors bpm-service
 * {@code com.fis.bpm.task.model.TaskClaimRequest}.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskFacadeClaimRequest {

    /**
     * UserId to assign the task to.
     */
    private String userId;
}
