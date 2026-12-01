package com.fis.bpm.task.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request payload for {@code POST /bpm/task/{id}/complete}.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskCompleteRequest {

    /**
     * Process variables to set on completion (nullable).
     */
    private Map<String, Object> variables;
}
