package com.fis.bpm.client.dto;

import lombok.Data;

/**
 * Mirrors bpm-service {@code com.fis.bpm.deploy.model.ProcessDefinitionView}.
 * Returned by the deploy-facade proxy {@code POST /bpm/deploy} and {@code GET /bpm/deploy/definitions}.
 *
 * @author system
 * @since 2026-07-06
 */
@Data
public class ProcessDefinitionViewDto {

    /**
     * Engine process definition id (version-specific).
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
