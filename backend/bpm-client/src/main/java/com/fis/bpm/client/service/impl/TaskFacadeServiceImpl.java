package com.fis.bpm.client.service.impl;

import com.fis.bpm.client.config.BpmRestClientConfig;
import com.fis.bpm.client.constants.BpmClientBeanNames;
import com.fis.bpm.client.dto.TaskSearchResultDto;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.model.request.TaskFacadeClaimRequest;
import com.fis.bpm.client.model.request.TaskFacadeCompleteRequest;
import com.fis.bpm.client.model.request.TaskFacadeSearchRequest;
import com.fis.bpm.client.model.request.TaskSearchFilterDto;
import com.fis.bpm.client.service.TaskFacadeService;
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

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * {@link TaskFacadeService} implementation — calls bpm-service's own {@code /bpm/task/*}
 * endpoints (NOT {@code /engine-rest}), reusing the same {@link BpmRestClientConfig}
 * RestClient/auth as the other bpm-client proxies. Mirrors
 * {@code com.fis.bpm.client.service.impl.WorkflowStartServiceImpl}, including its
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
public class TaskFacadeServiceImpl implements TaskFacadeService {

    private static final ParameterizedTypeReference<ApiResponse<TaskSearchResultDto>> TASK_SEARCH_RESULT_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<TaskViewDto>> TASK_VIEW_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<List<TaskViewDto>>> TASK_VIEW_LIST_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<List<String>>> STRING_LIST_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<Void>> VOID_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private final BpmRestClientConfig bpmRestClientConfig;

    @Qualifier(BpmClientBeanNames.BPM_REST_CLIENT_HELPER)
    private final RestClientHelper restClientHelper;

    @NonNull
    @Override
    public TaskSearchResultDto searchTasks(@Nullable TaskSearchFilterDto filter, int page, int size) {
        TaskFacadeSearchRequest body = TaskFacadeSearchRequest.builder()
                .filter(filter)
                .page(page)
                .size(size)
                .build();

        ApiResponse<TaskSearchResultDto> envelope = BpmClientUtils.exec(() ->
                restClientHelper.post(buildUrl("/bpm/task/search"), null, null, null, body, TASK_SEARCH_RESULT_ENVELOPE)
        );
        TaskSearchResultDto result = unwrap(envelope);
        return result != null ? result : emptyResult();
    }

    @Nullable
    @Override
    public TaskViewDto getTask(@NonNull String taskId) {
        Map<String, Object> path = RestClientUtils.pathVar("id", taskId);

        // "Not found" is an expected outcome here (task already completed / never existed) —
        // surface as null rather than the domain NotFoundException BpmClientUtils.exec() would raise.
        try {
            ApiResponse<TaskViewDto> envelope = restClientHelper.get(
                    buildUrl("/bpm/task/{id}"), null, path, null, TASK_VIEW_ENVELOPE);
            return unwrap(envelope);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return null;
            }
            throw RestClientExceptionUtils.mapByRegistry(ex);
        }
    }

    @Nullable
    @Override
    public TaskViewDto activeTaskByBusinessKey(@NonNull String businessKey) {
        Map<String, Object> query = RestClientUtils.query()
                .putIfHasText("businessKey", businessKey)
                .build();

        try {
            ApiResponse<TaskViewDto> envelope = restClientHelper.get(
                    buildUrl("/bpm/task/active-by-business-key"), null, null, query, TASK_VIEW_ENVELOPE);
            return unwrap(envelope);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return null;
            }
            throw RestClientExceptionUtils.mapByRegistry(ex);
        }
    }

    @NonNull
    @Override
    public List<TaskViewDto> activeTasksByBusinessKey(@NonNull String businessKey) {
        Map<String, Object> query = RestClientUtils.query()
                .putIfHasText("businessKey", businessKey)
                .build();

        ApiResponse<List<TaskViewDto>> envelope = BpmClientUtils.exec(() ->
                restClientHelper.get(
                        buildUrl("/bpm/task/active-tasks-by-business-key"), null, null, query, TASK_VIEW_LIST_ENVELOPE)
        );
        List<TaskViewDto> result = unwrap(envelope);
        return result != null ? result : Collections.emptyList();
    }

    @NonNull
    @Override
    public List<String> candidateGroups(@NonNull String taskId) {
        Map<String, Object> path = RestClientUtils.pathVar("id", taskId);

        ApiResponse<List<String>> envelope = BpmClientUtils.exec(() ->
                restClientHelper.get(buildUrl("/bpm/task/{id}/candidate-groups"), null, path, null, STRING_LIST_ENVELOPE)
        );
        List<String> result = unwrap(envelope);
        return result != null ? result : Collections.emptyList();
    }

    @Override
    public void claim(@NonNull String taskId, @NonNull String userId) {
        Map<String, Object> path = RestClientUtils.pathVar("id", taskId);
        TaskFacadeClaimRequest body = TaskFacadeClaimRequest.builder()
                .userId(userId)
                .build();

        BpmClientUtils.exec(() ->
                restClientHelper.post(buildUrl("/bpm/task/{id}/claim"), null, path, null, body, VOID_ENVELOPE)
        );
    }

    @Override
    public void complete(@NonNull String taskId, @Nullable Map<String, Object> variables) {
        Map<String, Object> path = RestClientUtils.pathVar("id", taskId);
        TaskFacadeCompleteRequest body = TaskFacadeCompleteRequest.builder()
                .variables(variables)
                .build();

        BpmClientUtils.exec(() ->
                restClientHelper.post(buildUrl("/bpm/task/{id}/complete"), null, path, null, body, VOID_ENVELOPE)
        );
    }

    // region Internals

    private String buildUrl(String path) {
        return bpmRestClientConfig.buildBaseUrl(path);
    }

    private static TaskSearchResultDto emptyResult() {
        TaskSearchResultDto empty = new TaskSearchResultDto();
        empty.setContent(Collections.emptyList());
        empty.setTotalElements(0L);
        return empty;
    }

    @Nullable
    private static <T> T unwrap(@Nullable ApiResponse<T> envelope) {
        return envelope != null ? envelope.getData() : null;
    }

    // endregion
}
