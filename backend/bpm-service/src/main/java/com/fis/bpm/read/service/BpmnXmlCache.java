package com.fis.bpm.read.service;

import lombok.NonNull;

/**
 * Caches BPMN 2.0 XML per process definition id. XML is immutable per {@code definitionId}
 * (a new deployment always gets a new definition id) so entries never need explicit
 * invalidation — see phase-07 §Key insights.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
public interface BpmnXmlCache {

    /**
     * Get the BPMN 2.0 XML for a process definition, reading through the engine on cache miss.
     *
     * @param processDefinitionId Flowable process definition id (not null)
     * @return BPMN XML as UTF-8 string, or {@code null} if the model could not be read
     *         (e.g. deployment resource missing) — caller must degrade gracefully.
     */
    String getXml(@NonNull String processDefinitionId);
}
