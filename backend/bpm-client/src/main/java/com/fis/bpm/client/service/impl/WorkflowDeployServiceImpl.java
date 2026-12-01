package com.fis.bpm.client.service.impl;

import com.fis.bpm.client.config.BpmRestClientConfig;
import com.fis.bpm.client.constants.BpmClientBeanNames;
import com.fis.bpm.client.dto.ProcessDefinitionViewDto;
import com.fis.bpm.client.model.request.WorkflowDeployRequest;
import com.fis.bpm.client.service.WorkflowDeployService;
import com.fis.bpm.client.util.BpmClientUtils;
import com.fis.bpm.client.util.RestClientExceptionUtils;
import com.fis.common.model.response.ApiResponse;
import com.fis.core.helper.RestClientHelper;
import com.fis.core.util.RestClientUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

/**
 * {@link WorkflowDeployService} implementation — calls bpm-service's own
 * {@code /bpm/deploy/*} endpoints (NOT {@code /engine-rest}), reusing the same
 * {@link BpmRestClientConfig} RestClient/auth as the other bpm-client proxies.
 * Mirrors {@code com.fis.bpm.client.service.impl.WorkflowReadFacadeServiceImpl}, including its
 * {@link ApiResponse} envelope-unwrap fix — bpm-service wraps every response body in
 * {@link ApiResponse} (via {@code ResponseBuilder}), so every call here deserializes into
 * {@code ApiResponse<DTO>} and unwraps {@link ApiResponse#getData()}.
 *
 * @author system
 * @since 2026-07-06
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnBean(BpmRestClientConfig.class)
public class WorkflowDeployServiceImpl implements WorkflowDeployService {

    private static final ParameterizedTypeReference<ApiResponse<ProcessDefinitionViewDto>> DEFINITION_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<List<ProcessDefinitionViewDto>>> DEFINITION_LIST_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<Integer>> COUNT_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<String>> XML_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private final BpmRestClientConfig bpmRestClientConfig;

    @Qualifier(BpmClientBeanNames.BPM_REST_CLIENT_HELPER)
    private final RestClientHelper restClientHelper;

    @NonNull
    @Override
    public ProcessDefinitionViewDto deploy(@NonNull String key, String name, @NonNull String bpmnXml,
                                           String originalKey) {
        WorkflowDeployRequest body = WorkflowDeployRequest.builder()
                .key(key)
                .name(name)
                .bpmnXml(bpmnXml)
                .originalKey(originalKey)
                .build();

        ApiResponse<ProcessDefinitionViewDto> envelope = BpmClientUtils.exec(() ->
                restClientHelper.post(buildUrl("/bpm/deploy"), null, null, null, body, DEFINITION_ENVELOPE)
        );
        return unwrap(envelope);
    }

    @NonNull
    @Override
    public List<ProcessDefinitionViewDto> listLatestDefinitions() {
        ApiResponse<List<ProcessDefinitionViewDto>> envelope = BpmClientUtils.exec(() ->
                restClientHelper.get(buildUrl("/bpm/deploy/definitions"), null, null, null, DEFINITION_LIST_ENVELOPE)
        );
        List<ProcessDefinitionViewDto> result = unwrap(envelope);
        return result != null ? result : List.of();
    }

    @Override
    public String getDefinitionXml(@NonNull String definitionId) {
        Map<String, Object> path = RestClientUtils.pathVar("id", definitionId);

        // "Not found" is an expected outcome (definition/model missing) — surface as null
        // rather than the domain NotFoundException that BpmClientUtils.exec() would raise.
        try {
            ApiResponse<String> envelope = restClientHelper.get(
                    buildUrl("/bpm/deploy/definitions/{id}/xml"), null, path, null, XML_ENVELOPE);
            return unwrap(envelope);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return null;
            }
            throw RestClientExceptionUtils.mapByRegistry(ex);
        }
    }

    @Override
    public int suspendByKey(@NonNull String key) {
        Map<String, Object> query = Map.of("key", key);
        ApiResponse<Integer> envelope = BpmClientUtils.exec(() ->
                restClientHelper.post(buildUrl("/bpm/deploy/suspend"), null, null, query, null, COUNT_ENVELOPE)
        );
        Integer count = unwrap(envelope);
        return count != null ? count : 0;
    }

    // region Internals

    private String buildUrl(String path) {
        return bpmRestClientConfig.buildBaseUrl(path);
    }

    @Nullable
    private static <T> T unwrap(@Nullable ApiResponse<T> envelope) {
        return envelope != null ? envelope.getData() : null;
    }

    // endregion
}
