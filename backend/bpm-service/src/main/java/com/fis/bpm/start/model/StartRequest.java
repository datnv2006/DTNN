package com.fis.bpm.start.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request payload for {@code POST /bpm/start} — starts a process instance in-JVM via
 * {@code RuntimeService.startProcessInstanceByKey(key, businessKey, variables)}.
 * The caller ({@code business-service}) builds {@code businessKey} (convention
 * {@code {entityType}:{entityId}}); this facade never derives it — engine-focused only,
 * no domain knowledge. See phase-04-start-process-businesskey.md.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StartRequest {

    /**
     * Process definition key ({@code bpmn:process id}) to start the latest deployed version of.
     */
    private String processKey;

    /**
     * Business key to attach to the new instance, convention {@code {entityType}:{entityId}}.
     */
    private String businessKey;

    /**
     * Process variables to seed the instance with (nullable — engine defaults to empty).
     */
    private Map<String, Object> variables;
}
