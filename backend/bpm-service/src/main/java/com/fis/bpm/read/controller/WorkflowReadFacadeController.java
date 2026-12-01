package com.fis.bpm.read.controller;

import com.fis.bpm.read.model.ApprovalSource;
import com.fis.bpm.read.model.InstanceState;
import com.fis.bpm.read.model.WfDefinition;
import com.fis.bpm.read.service.WorkflowReadFacadeService;
import com.fis.common.constants.ResponseCode;
import com.fis.common.constants.ResponseDescription;
import com.fis.core.exception.NotFoundException;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal read-only facade over the embedded Flowable engine. Aggregates several engine
 * reads into a single response so {@code business-service} needs exactly 1 network hop per
 * screen (Monitor / Approval-history) instead of fanning out multiple engine calls.
 *
 * <p><b>Internal only</b> — not exposed via api-gateway; called by {@code business-service}
 * through {@code bpm-client}'s read-facade proxy. See phase-07-bpm-service-read-facade.md.</p>
 *
 * @author Phuc Vu Minh
 * @since 06/07/2026
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/bpm/read")
@Tag(name = "BPM Read Facade", description = "Internal in-JVM aggregation of Flowable engine reads (not exposed to FE/api-gateway).")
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
            description = "Aggregates token position, completed nodes, process name and BPMN XML for a single instance (Monitor screen).",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.NOT_FOUND, description = "Instance not found (neither runtime nor historic)")
            }
    )
    @GetMapping("/instance-state/{instanceId}")
    public ResponseEntity<Object> instanceState(
            @Parameter(description = "Process instance id")
            @PathVariable("instanceId") String instanceId) {
        InstanceState state = workflowReadFacadeService.instanceState(instanceId);
        if (state == null) {
            return ResponseBuilder.notFound();
        }
        return ResponseBuilder.ok(state);
    }

    @Operation(
            summary = "Get aggregated approval source",
            description = "Resolves the process instance by businessKey (runtime -> historic fallback) and aggregates "
                    + "diagram state, historic user tasks and decision variables for business-service to build ApprovalHistory.",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @GetMapping("/approval-source")
    public ResponseEntity<Object> approvalSource(
            @Parameter(description = "Business key, convention {entityType}:{entityId}")
            @RequestParam(name = "businessKey") String businessKey) {
        ApprovalSource source = workflowReadFacadeService.approvalSource(businessKey);
        return ResponseBuilder.ok(source);
    }

    @Operation(
            summary = "List approval steps of latest process definition",
            description = "Lists the BPMN userTask steps (in flow order) of the latest deployed process definition "
                    + "for a key — powers the FE approver-count badge + approver-assignment dialog. "
                    + "Returns an empty list when the definition/model cannot be resolved (not an error).",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @GetMapping("/definition-steps")
    public ResponseEntity<Object> definitionSteps(
            @Parameter(description = "Process definition key")
            @RequestParam(name = "procDefKey") String procDefKey,
            @Parameter(description = "Business key của hồ sơ — có instance đang chạy thì đọc bước theo version instance đó, "
                    + "không thì bản latest")
            @RequestParam(name = "businessKey", required = false) String businessKey) {
        return ResponseBuilder.ok(workflowReadFacadeService.definitionSteps(procDefKey, businessKey));
    }

    @Operation(
            summary = "Đọc cây bước nghiệp vụ của một luồng",
            description = "Dựng cây bước (tab tra cứu + cây tiến trình) từ BPMN đã deploy, bản latestVersion. "
                    + "Thay cho cấu hình khai cứng ở FE (services/workflow-config/flows/*.ts). "
                    + "Chỉ đọc ĐỊNH NGHĨA — không khởi tạo process instance nào.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.NOT_FOUND, description = "Chưa deploy luồng nào có flowId này")
            }
    )
    @GetMapping("/flow-definition/{flowId}")
    public ResponseEntity<Object> flowDefinition(
            @Parameter(description = "process.id trong BPMN (= process definition key), vd lt-dau-thau")
            @PathVariable("flowId") String flowId) {
        WfDefinition definition = workflowReadFacadeService.flowDefinition(flowId);
        if (definition == null) {
            // 404 chứ KHÔNG phải 200 kèm cây rỗng: "chưa deploy" và "đã deploy nhưng không có bước
            // nào" là hai chuyện khác nhau, runner cần phân biệt để báo đúng cho người dùng.
            throw new NotFoundException("Chưa deploy quy trình nào có flowId: " + flowId);
        }
        return ResponseBuilder.ok(definition);
    }
}
