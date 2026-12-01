package com.fis.bpm.client.controller;

import com.fis.bpm.client.config.BpmRestClientConfig;
import com.fis.bpm.client.dto.ApprovalSourceDto;
import com.fis.bpm.client.dto.InstanceStateDto;
import com.fis.bpm.client.dto.WfDefinitionDto;
import com.fis.bpm.client.service.WorkflowReadFacadeService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Proxy controller exposing bpm-service's read-facade ({@code /bpm/read/*}) through the
 * bpm-client SDK, so consumers (business-service) use the same controller/service pattern
 * as the other BPM proxies. See phase-07-bpm-service-read-facade.md.
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/bpm/read")
@ConditionalOnBean(BpmRestClientConfig.class)
@Tag(name = "BPM Read Facade Proxy", description = "Proxy for bpm-service's internal in-JVM read-facade.")
public class WorkflowReadFacadeController {

    private final WorkflowReadFacadeService workflowReadFacadeService;

    @Operation(
            summary = "List process instances",
            description = "Lists running and/or finished process instances, optionally filtered by process definition key.",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @GetMapping("/instances")
    public ResponseEntity<Object> listInstances(
            @Parameter(description = "Process definition key filter (optional)")
            @RequestParam(name = "procDefKey", required = false) String procDefKey,
            @Parameter(description = "true = only running instances, false = only finished instances, omitted = both")
            @RequestParam(name = "active", required = false) Boolean active) {
        return ResponseBuilder.ok(workflowReadFacadeService.listInstances(procDefKey, active));
    }

    @Operation(
            summary = "Get aggregated instance state",
            description = "Aggregates token position, completed nodes, process name and BPMN XML for a single instance.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.NOT_FOUND, description = "Instance not found")
            }
    )
    @GetMapping("/instance-state/{instanceId}")
    public ResponseEntity<Object> instanceState(
            @Parameter(description = "Process instance id")
            @PathVariable("instanceId") String instanceId) {
        InstanceStateDto state = workflowReadFacadeService.instanceState(instanceId);
        if (state == null) {
            return ResponseBuilder.notFound();
        }
        return ResponseBuilder.ok(state);
    }

    @Operation(
            summary = "Get aggregated approval source",
            description = "Resolves the process instance by businessKey and aggregates diagram state, "
                    + "historic user tasks and decision variables for building ApprovalHistory.",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @GetMapping("/approval-source")
    public ResponseEntity<Object> approvalSource(
            @Parameter(description = "Business key, convention {entityType}:{entityId}")
            @RequestParam(name = "businessKey") String businessKey) {
        ApprovalSourceDto source = workflowReadFacadeService.approvalSource(businessKey);
        return ResponseBuilder.ok(source);
    }

    @Operation(
            summary = "Doc cay buoc nghiep vu cua mot luong",
            description = "Dung cay buoc (tab tra cuu + cay tien trinh) tu BPMN da deploy. "
                    + "Day la endpoint runner goi de thay cau hinh khai cung o FE. "
                    + "404 = chua deploy luong nao mang flowId nay (vd chua bam Dong bo tren man Thiet ke quy trinh).",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.NOT_FOUND, description = "Chua deploy luong nao co flowId nay")
            }
    )
    @GetMapping("/flow-definition/{flowId}")
    public ResponseEntity<Object> flowDefinition(
            @Parameter(description = "process.id trong BPMN (= process definition key), vd lt-dau-thau")
            @PathVariable("flowId") String flowId) {
        WfDefinitionDto definition = workflowReadFacadeService.flowDefinition(flowId);
        if (definition == null) {
            return ResponseBuilder.notFound();
        }
        return ResponseBuilder.ok(definition);
    }
}
