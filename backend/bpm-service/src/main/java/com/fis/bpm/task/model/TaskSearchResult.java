package com.fis.bpm.task.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Paged result of {@code POST /bpm/task/search} — {@link org.flowable.task.api.TaskQuery}
 * has its own {@code listPage(start, size)}/{@code count()} pair (not Spring Data
 * {@code Pageable}), so this facade returns a minimal page envelope rather than
 * {@code com.fis.common.model.response.PageableResponse} directly; the bpm-client proxy
 * maps 1:1 onto the same shape.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskSearchResult {

    /**
     * Tasks for the requested page.
     */
    private List<TaskView> content;

    /**
     * Total number of tasks matching the filter (ignoring paging).
     */
    private long totalElements;
}
