package com.fis.bpm.client.service.impl;

import com.fis.bpm.client.config.BpmRestClientConfig;
import com.fis.bpm.client.constants.BpmClientBeanNames;
import com.fis.bpm.client.dto.EndResultDto;
import com.fis.bpm.client.dto.StartResultDto;
import com.fis.bpm.client.model.request.WorkflowEndRequest;
import com.fis.bpm.client.model.request.WorkflowStartRequest;
import com.fis.bpm.client.model.request.WorkflowVariablesRequest;
import com.fis.bpm.client.service.WorkflowStartService;
import com.fis.bpm.client.util.BpmClientUtils;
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

import java.util.List;
import java.util.Map;

/**
 * {@link WorkflowStartService} implementation — calls bpm-service's own
 * {@code /bpm/start/*} endpoints (NOT {@code /engine-rest}), reusing the same
 * {@link BpmRestClientConfig} RestClient/auth as the other bpm-client proxies.
 * Mirrors {@code com.fis.bpm.client.service.impl.WorkflowDeployServiceImpl}, including its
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
public class WorkflowStartServiceImpl implements WorkflowStartService {

    private static final ParameterizedTypeReference<ApiResponse<StartResultDto>> START_RESULT_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<Boolean>> BOOLEAN_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<EndResultDto>> END_RESULT_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<Map<String, Object>>> MAP_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private final BpmRestClientConfig bpmRestClientConfig;

    @Qualifier(BpmClientBeanNames.BPM_REST_CLIENT_HELPER)
    private final RestClientHelper restClientHelper;

    @NonNull
    @Override
    public StartResultDto start(@NonNull String processKey, @NonNull String businessKey, @Nullable Map<String, Object> variables) {
        WorkflowStartRequest body = WorkflowStartRequest.builder()
                .processKey(processKey)
                .businessKey(businessKey)
                .variables(variables)
                .build();

        ApiResponse<StartResultDto> envelope = BpmClientUtils.exec(() ->
                restClientHelper.post(buildUrl("/bpm/start"), null, null, null, body, START_RESULT_ENVELOPE)
        );
        return unwrap(envelope);
    }

    @Override
    public boolean existsActiveByBusinessKey(@NonNull String businessKey) {
        Map<String, Object> query = RestClientUtils.query()
                .putIfHasText("businessKey", businessKey)
                .build();

        ApiResponse<Boolean> envelope = BpmClientUtils.exec(() ->
                restClientHelper.get(buildUrl("/bpm/start/active-by-business-key"), null, null, query, BOOLEAN_ENVELOPE)
        );
        Boolean result = unwrap(envelope);
        return Boolean.TRUE.equals(result);
    }

    @NonNull
    @Override
    public EndResultDto endByBusinessKey(@NonNull String businessKey, @NonNull String reason,
                                         @Nullable String processKey, @Nullable Map<String, Object> variables) {
        WorkflowEndRequest body = WorkflowEndRequest.builder()
                .businessKey(businessKey)
                .reason(reason)
                .processKey(processKey)
                .variables(variables)
                .build();

        ApiResponse<EndResultDto> envelope = BpmClientUtils.exec(() ->
                restClientHelper.post(buildUrl("/bpm/start/end-by-business-key"), null, null, null, body, END_RESULT_ENVELOPE)
        );
        EndResultDto result = unwrap(envelope);
        return result != null ? result : EndResultDto.builder().processInstanceIds(List.of()).build();
    }

    @NonNull
    @Override
    public Map<String, Object> variables(@NonNull String processInstanceId, @Nullable String prefix) {
        Map<String, Object> query = RestClientUtils.query()
                .putIfHasText("processInstanceId", processInstanceId)
                .putIfHasText("prefix", prefix)
                .build();

        ApiResponse<Map<String, Object>> envelope = BpmClientUtils.exec(() ->
                restClientHelper.get(buildUrl("/bpm/start/variables"), null, null, query, MAP_ENVELOPE)
        );
        Map<String, Object> result = unwrap(envelope);
        return result != null ? result : Map.of();
    }

    @Override
    public void setVariables(@NonNull String processInstanceId, @NonNull Map<String, Object> variables) {
        WorkflowVariablesRequest body = WorkflowVariablesRequest.builder()
                .processInstanceId(processInstanceId)
                .variables(variables)
                .build();

        BpmClientUtils.exec(() ->
                restClientHelper.post(buildUrl("/bpm/start/variables"), null, null, null, body, BOOLEAN_ENVELOPE)
        );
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
