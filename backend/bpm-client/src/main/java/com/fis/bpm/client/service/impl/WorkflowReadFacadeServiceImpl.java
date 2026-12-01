package com.fis.bpm.client.service.impl;

import com.fis.bpm.client.config.BpmRestClientConfig;
import com.fis.bpm.client.constants.BpmClientBeanNames;
import com.fis.bpm.client.dto.ApprovalSourceDto;
import com.fis.bpm.client.dto.ApprovalStepDefDto;
import com.fis.bpm.client.dto.InstanceStateDto;
import com.fis.bpm.client.dto.InstanceSummaryDto;
import com.fis.bpm.client.dto.WfDefinitionDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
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
 * {@link WorkflowReadFacadeService} implementation — calls bpm-service's own
 * {@code /bpm/read/*} endpoints (NOT {@code /engine-rest}), reusing the same
 * {@link BpmRestClientConfig} RestClient/auth as the other bpm-client proxies.
 *
 * <p>bpm-service wraps every response body in {@link ApiResponse} (via {@code ResponseBuilder}),
 * so every call here deserializes into {@code ApiResponse<DTO>} and unwraps {@link ApiResponse#getData()}
 * — deserializing straight into the bare DTO type would silently produce an all-null/default object
 * (Jackson ignores the unrecognized {@code message}/{@code meta} envelope fields).</p>
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnBean(BpmRestClientConfig.class)
public class WorkflowReadFacadeServiceImpl implements WorkflowReadFacadeService {

    private static final ParameterizedTypeReference<ApiResponse<List<InstanceSummaryDto>>> INSTANCE_SUMMARY_LIST_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<InstanceStateDto>> INSTANCE_STATE_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<ApprovalSourceDto>> APPROVAL_SOURCE_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<List<ApprovalStepDefDto>>> APPROVAL_STEP_DEF_LIST_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private static final ParameterizedTypeReference<ApiResponse<WfDefinitionDto>> FLOW_DEFINITION_ENVELOPE =
            new ParameterizedTypeReference<>() {
            };

    private final BpmRestClientConfig bpmRestClientConfig;

    @Qualifier(BpmClientBeanNames.BPM_REST_CLIENT_HELPER)
    private final RestClientHelper restClientHelper;

    @NonNull
    @Override
    public List<InstanceSummaryDto> listInstances(@Nullable String procDefKey, @Nullable Boolean active) {
        Map<String, Object> query = RestClientUtils.query()
                .putIfHasText("procDefKey", procDefKey)
                .putIfNotNull("active", active)
                .build();

        ApiResponse<List<InstanceSummaryDto>> envelope = BpmClientUtils.exec(() ->
                restClientHelper.get(buildUrl("/bpm/read/instances"), null, null, query, INSTANCE_SUMMARY_LIST_ENVELOPE)
        );
        List<InstanceSummaryDto> result = unwrap(envelope);
        return result != null ? result : List.of();
    }

    @Nullable
    @Override
    public InstanceStateDto instanceState(@NonNull String instanceId) {
        Map<String, Object> path = RestClientUtils.pathVar("instanceId", instanceId);

        // "Not found" is an expected outcome here (instance never existed) — surface as null
        // rather than the domain NotFoundException that BpmClientUtils.exec() would raise.
        try {
            ApiResponse<InstanceStateDto> envelope = restClientHelper.get(
                    buildUrl("/bpm/read/instance-state/{instanceId}"), null, path, null, INSTANCE_STATE_ENVELOPE);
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
    public ApprovalSourceDto approvalSource(@NonNull String businessKey) {
        Map<String, Object> query = RestClientUtils.query()
                .putIfHasText("businessKey", businessKey)
                .build();

        ApiResponse<ApprovalSourceDto> envelope = BpmClientUtils.exec(() ->
                restClientHelper.get(buildUrl("/bpm/read/approval-source"), null, null, query, APPROVAL_SOURCE_ENVELOPE)
        );
        ApprovalSourceDto result = unwrap(envelope);
        return result != null ? result : new ApprovalSourceDto();
    }

    @NonNull
    @Override
    public List<ApprovalStepDefDto> definitionSteps(@NonNull String procDefKey) {
        return definitionSteps(procDefKey, null);
    }

    @NonNull
    @Override
    public List<ApprovalStepDefDto> definitionSteps(@NonNull String procDefKey, String businessKey) {
        Map<String, Object> query = RestClientUtils.query()
                .putIfHasText("procDefKey", procDefKey)
                .putIfHasText("businessKey", businessKey)
                .build();

        ApiResponse<List<ApprovalStepDefDto>> envelope = BpmClientUtils.exec(() ->
                restClientHelper.get(buildUrl("/bpm/read/definition-steps"), null, null, query, APPROVAL_STEP_DEF_LIST_ENVELOPE)
        );
        List<ApprovalStepDefDto> result = unwrap(envelope);
        return result != null ? result : List.of();
    }

    @Nullable
    @Override
    public WfDefinitionDto flowDefinition(@NonNull String flowId) {
        Map<String, Object> path = RestClientUtils.pathVar("flowId", flowId);

        // 404 = chua deploy luong nao mang key nay. Day la ket qua HOP LE (vd luong moi ve chua
        // bam Dong bo), tra null de caller tu quyet - khong nem NotFoundException nhu
        // BpmClientUtils.exec() se lam. Cung khuon voi instanceState() ben tren.
        try {
            ApiResponse<WfDefinitionDto> envelope = restClientHelper.get(
                    buildUrl("/bpm/read/flow-definition/{flowId}"), null, path, null, FLOW_DEFINITION_ENVELOPE);
            return unwrap(envelope);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return null;
            }
            throw RestClientExceptionUtils.mapByRegistry(ex);
        }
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
