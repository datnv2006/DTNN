package com.fis.bpm.start.controller;

import com.fis.bpm.start.model.EndRequest;
import com.fis.bpm.start.model.EndResult;
import com.fis.bpm.start.model.StartRequest;
import com.fis.bpm.start.model.StartResult;
import com.fis.bpm.start.model.VariablesRequest;
import com.fis.bpm.start.service.WorkflowStartService;
import com.fis.common.constants.ResponseCode;
import com.fis.common.constants.ResponseDescription;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal write-facade over the embedded Flowable engine — start a process instance with a
 * businessKey, and check active-instance existence by businessKey. <b>Internal only</b> —
 * not exposed via api-gateway; called by {@code business-service} through {@code bpm-client}'s
 * start proxy. See phase-04-start-process-businesskey.md.
 *
 * @author system
 * @since 2026-07-06
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/bpm/start")
@Tag(name = "BPM Start Facade", description = "Internal in-JVM Flowable process start + businessKey guard (not exposed to FE/api-gateway).")
public class WorkflowStartController {

    private final WorkflowStartService workflowStartService;

    @Operation(
            summary = "Start a process instance with a businessKey",
            description = "Starts the latest deployed version of the given process key, attaching the given "
                    + "businessKey and seeding process variables.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Invalid request or no deployed definition for the key")
            }
    )
    @PostMapping
    public ResponseEntity<Object> start(@RequestBody StartRequest request) {
        StartResult result = workflowStartService.start(request.getProcessKey(), request.getBusinessKey(), request.getVariables());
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

    @Operation(
            summary = "End all running instances of a businessKey without completing tasks",
            description = "Deletes every running (active or suspended) instance of the businessKey with the given "
                    + "reason (kept in ACT_HI_PROCINST.DELETE_REASON_). If none is running and processKey is given, "
                    + "starts one and ends it immediately in the same transaction, so history still records it. "
                    + "Use case: record approved outside the system. NOT idempotent when processKey is given: "
                    + "a retry after success finds nothing running and records a second instance — callers must "
                    + "guard by their own record status before calling.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Missing businessKey/reason or engine rejected")
            }
    )
    @PostMapping("/end-by-business-key")
    public ResponseEntity<Object> endByBusinessKey(@RequestBody EndRequest request) {
        EndResult result = workflowStartService.endByBusinessKey(request.getBusinessKey(), request.getReason(),
                request.getProcessKey(), request.getVariables());
        return ResponseBuilder.ok(result);
    }

    @Operation(
            summary = "Read variables of a running instance",
            description = "Variables whose name starts with prefix (all when blank). Instance not running ⇒ empty map.",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @GetMapping("/variables")
    public ResponseEntity<Object> variables(
            @RequestParam(name = "processInstanceId") String processInstanceId,
            @RequestParam(name = "prefix", required = false) String prefix) {
        return ResponseBuilder.ok(workflowStartService.variables(processInstanceId, prefix));
    }

    @Operation(
            summary = "Set variables on a running instance",
            description = "Overwrites same-name variables. Instance not running ⇒ 400.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Missing params or instance not running")
            }
    )
    @PostMapping("/variables")
    public ResponseEntity<Object> setVariables(@RequestBody VariablesRequest request) {
        workflowStartService.setVariables(request.getProcessInstanceId(), request.getVariables());
        return ResponseBuilder.ok(true);
    }
}
