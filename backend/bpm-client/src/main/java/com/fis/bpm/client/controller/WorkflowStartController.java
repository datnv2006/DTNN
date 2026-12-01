package com.fis.bpm.client.controller;

import com.fis.bpm.client.config.BpmRestClientConfig;
import com.fis.bpm.client.dto.StartResultDto;
import com.fis.bpm.client.model.request.WorkflowStartRequest;
import com.fis.bpm.client.service.WorkflowStartService;
import com.fis.common.constants.ResponseCode;
import com.fis.common.constants.ResponseDescription;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Proxy controller exposing bpm-service's start-facade ({@code /bpm/start/*}) through the
 * bpm-client SDK, so consumers (business-service) use the same controller/service pattern
 * as the other BPM proxies. See phase-04-start-process-businesskey.md.
 *
 * @author system
 * @since 2026-07-06
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/bpm/start")
@ConditionalOnBean(BpmRestClientConfig.class)
@Tag(name = "BPM Start Facade Proxy", description = "Proxy for bpm-service's internal in-JVM start-facade.")
public class WorkflowStartController {

    private final WorkflowStartService workflowStartService;

    @Operation(
            summary = "Start a process instance with a businessKey",
            description = "Starts the latest deployed version of the given process key, attaching the given businessKey.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Invalid request or no deployed definition for the key")
            }
    )
    @PostMapping
    public ResponseEntity<Object> start(@RequestBody WorkflowStartRequest request) {
        StartResultDto result = workflowStartService.start(request.getProcessKey(), request.getBusinessKey(), request.getVariables());
        return ResponseBuilder.ok(result);
    }

    @Operation(
            summary = "Check active-instance existence by businessKey",
            description = "Returns true if at least one active (not-yet-ended) process instance exists for the given businessKey.",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @GetMapping("/active-by-business-key")
    public ResponseEntity<Object> existsActiveByBusinessKey(
            @Parameter(description = "Business key, convention {entityType}:{entityId}")
            @RequestParam(name = "businessKey") String businessKey) {
        boolean exists = workflowStartService.existsActiveByBusinessKey(businessKey);
        return ResponseBuilder.ok(exists);
    }
}
