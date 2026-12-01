package com.fis.bpm.deploy.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Lightweight view of a Flowable {@code ProcessDefinition} — id/key/name/version only.
 * Returned by {@code GET /bpm/deploy/definitions} and as the deploy result payload.
 * Field shape mirrors the FE contract {@code WfDefinition} (see workflow.types.ts).
 *
 * @author system
 * @since 2026-07-06
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProcessDefinitionView {

    /**
     * Engine process definition id (version-specific), e.g. {@code loan-approval:3:abcd1234}.
     */
    private String id;

    /**
     * Process definition key ({@code bpmn:process id}).
     */
    private String key;

    /**
     * Process definition display name.
     */
    private String name;

    /**
     * Version number, auto-incremented by the engine per key on each deploy.
     */
    private int version;
}
