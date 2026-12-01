package com.fis.bpm.client.service;

import com.fis.bpm.client.dto.ProcessDefinitionViewDto;
import org.springframework.lang.NonNull;

import java.util.List;

/**
 * Thin proxy SDK for bpm-service's internal deploy-facade ({@code /bpm/deploy/*}).
 * Calls bpm-service's own endpoints (NOT {@code /engine-rest}) — write goes in-JVM inside
 * bpm-service, this is only the HTTP hop between business-service and bpm-service.
 * See phase-02-deploy-and-definitions.md.
 *
 * @author system
 * @since 2026-07-06
 */
public interface WorkflowDeployService {

    /**
     * Deploy a BPMN 2.0 XML resource under the given process key.
     *
     * @param key         process definition key ({@code bpmn:process id})
     * @param name        deployment display name (nullable — bpm-service falls back to {@code key})
     * @param bpmnXml     raw BPMN 2.0 XML content (not null/blank)
     * @param originalKey khoá trước khi sửa; {@code null} = tạo mới. bpm-service từ chối khi
     *                    {@code key} đã thuộc quy trình khác
     * @return the resulting process definition (id/key/name/version)
     * @throws org.springframework.web.client.RestClientException mapped domain exception on 4xx/5xx
     *                                                            (e.g. invalid XML -> BadRequestException)
     */
    @NonNull
    ProcessDefinitionViewDto deploy(@NonNull String key, String name, @NonNull String bpmnXml, String originalKey);

    /**
     * List the latest version of every deployed process definition.
     *
     * @return process definitions (never null, possibly empty)
     */
    @NonNull
    List<ProcessDefinitionViewDto> listLatestDefinitions();

    /**
     * Get the BPMN 2.0 XML for a process definition id.
     *
     * @param definitionId process definition id
     * @return BPMN XML, or {@code null} if the definition/model was not found (404)
     */
    String getDefinitionXml(@NonNull String definitionId);

    /**
     * Tạm dừng mọi phiên bản của {@code key} trong engine (xoá quy trình): hồ sơ mới không khởi động
     * được, hồ sơ đang chạy dở vẫn đi tiếp.
     *
     * @param key process definition key
     * @return số phiên bản vừa bị dừng; 0 nếu khoá chưa deploy hoặc đã dừng từ trước
     */
    int suspendByKey(@NonNull String key);
}
