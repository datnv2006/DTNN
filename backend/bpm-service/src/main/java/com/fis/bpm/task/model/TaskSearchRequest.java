package com.fis.bpm.task.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for {@code POST /bpm/task/search} — filter + 0-based page/size,
 * mirroring the {@code com.fis.common.model.request.SearchRequest} shape used elsewhere
 * in the codebase, kept local here since this facade must stay dependency-light
 * (no {@code fis-common} coupling for its own DTOs).
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskSearchRequest {

    /**
     * Filter criteria (all fields optional).
     */
    private TaskSearchFilter filter;

    /**
     * 0-based page number (default 0).
     */
    @Builder.Default
    private int page = 0;

    /**
     * Page size (default 10).
     */
    @Builder.Default
    private int size = 10;
}
