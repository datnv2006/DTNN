package com.fis.bpm.client.dto;

import lombok.Data;

import java.util.List;

/**
 * Mirrors bpm-service {@code com.fis.bpm.task.model.TaskSearchResult}.
 * Returned by the task-facade proxy's search method.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
public class TaskSearchResultDto {

    /**
     * Tasks for the requested page.
     */
    private List<TaskViewDto> content;

    /**
     * Total number of tasks matching the filter (ignoring paging).
     */
    private long totalElements;
}
