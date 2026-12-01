package com.fis.bpm.task.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for {@code POST /bpm/task/{id}/claim}.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskClaimRequest {

    /**
     * UserId to assign the task to.
     */
    private String userId;
}
