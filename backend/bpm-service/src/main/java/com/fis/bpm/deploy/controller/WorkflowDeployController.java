package com.fis.bpm.deploy.controller;

import com.fis.bpm.deploy.model.DeployRequest;
import com.fis.bpm.deploy.model.ProcessDefinitionView;
import com.fis.bpm.deploy.service.WorkflowDeployService;
import com.fis.bpm.read.service.BpmnXmlCache;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Internal write-facade over the embedded Flowable engine — deploy BPMN XML and read back
 * process definitions/XML. <b>Internal only</b> — not exposed via api-gateway; called by
 * {@code business-service} through {@code bpm-client}'s deploy proxy.
 * See phase-02-deploy-and-definitions.md.
 *
 * @author system
 * @since 2026-07-06
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/bpm/deploy")
@Tag(name = "BPM Deploy Facade", description = "Internal in-JVM Flowable deploy + process-definition reads (not exposed to FE/api-gateway).")
public class WorkflowDeployController {

    private final WorkflowDeployService workflowDeployService;
    private final BpmnXmlCache bpmnXmlCache;

    @Operation(
            summary = "Deploy a BPMN 2.0 XML resource",
            description = "Deploys the given XML under the given process key; the engine auto-bumps version. "
                    + "Duplicate-filtering is enabled — deploying byte-identical XML again does not bump version. "
                    + "Gửi kèm `originalKey` để phân biệt tạo mới với sửa: bỏ trống = tạo mới, và khi đó "
                    + "`key` đã thuộc quy trình khác sẽ bị từ chối thay vì âm thầm ghi đè.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST,
                            description = "BPMN XML không hợp lệ, hoặc khoá đã thuộc quy trình khác")
            }
    )
    @PostMapping
    public ResponseEntity<Object> deploy(@RequestBody DeployRequest request) {
        ProcessDefinitionView result = workflowDeployService.deploy(
                request.getKey(), request.getName(), request.getBpmnXml(), request.getOriginalKey());
        return ResponseBuilder.ok(result);
    }

    @Operation(
            summary = "Suspend every version of a process key",
            description = "Dùng khi xoá quy trình: hồ sơ mới không khởi động được theo khoá này, hồ sơ "
                    + "đang chạy dở vẫn đi tiếp. Trả về số phiên bản vừa bị dừng (0 = chưa deploy / đã dừng).",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @PostMapping("/suspend")
    public ResponseEntity<Object> suspend(@RequestParam("key") String key) {
        return ResponseBuilder.ok(workflowDeployService.suspendByKey(key));
    }

    @Operation(
            summary = "List latest process definitions",
            description = "Lists the latest deployed version of every process definition key.",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @GetMapping("/definitions")
    public ResponseEntity<Object> listDefinitions() {
        List<ProcessDefinitionView> definitions = workflowDeployService.listLatestDefinitions();
        return ResponseBuilder.ok(definitions);
    }

    @Operation(
            summary = "Get BPMN XML for a process definition",
            description = "Reads the BPMN 2.0 XML for a given definition id, backed by the shared "
                    + "read-facade cache (immutable per definitionId).",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.NOT_FOUND, description = "Definition or its BPMN model not found")
            }
    )
    @GetMapping("/definitions/{id}/xml")
    public ResponseEntity<Object> getDefinitionXml(
            @Parameter(description = "Process definition id")
            @PathVariable("id") String definitionId) {
        String xml = bpmnXmlCache.getXml(definitionId);
        if (xml == null) {
            return ResponseBuilder.notFound();
        }
        return ResponseBuilder.ok(xml);
    }
}
