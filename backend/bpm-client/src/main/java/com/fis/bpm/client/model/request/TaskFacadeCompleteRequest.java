package com.fis.bpm.client.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request payload for the task-facade proxy complete method — mirrors bpm-service
 * {@code com.fis.bpm.task.model.TaskCompleteRequest}.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskFacadeCompleteRequest {

    /**
     * Process variables to set on completion (nullable).
     */
    private Map<String, Object> variables;
}
