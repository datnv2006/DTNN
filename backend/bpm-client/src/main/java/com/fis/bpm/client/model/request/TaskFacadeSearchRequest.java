package com.fis.bpm.client.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for the task-facade proxy search method — mirrors bpm-service
 * {@code com.fis.bpm.task.model.TaskSearchRequest}.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskFacadeSearchRequest {

    /**
     * Filter criteria (all fields optional).
     */
    private TaskSearchFilterDto filter;

    /**
     * 0-based page number.
     */
    private int page;

    /**
     * Page size.
     */
    private int size;
}
