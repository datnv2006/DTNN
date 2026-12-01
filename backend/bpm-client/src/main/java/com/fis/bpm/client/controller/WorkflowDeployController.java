package com.fis.bpm.client.controller;

import com.fis.bpm.client.config.BpmRestClientConfig;
import com.fis.bpm.client.dto.ProcessDefinitionViewDto;
import com.fis.bpm.client.model.request.WorkflowDeployRequest;
import com.fis.bpm.client.service.WorkflowDeployService;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Proxy controller exposing bpm-service's deploy-facade ({@code /bpm/deploy/*}) through the
 * bpm-client SDK, so consumers (business-service) use the same controller/service pattern
 * as the other BPM proxies. See phase-02-deploy-and-definitions.md.
 *
 * @author system
 * @since 2026-07-06
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/bpm/deploy")
@ConditionalOnBean(BpmRestClientConfig.class)
@Tag(name = "BPM Deploy Facade Proxy", description = "Proxy for bpm-service's internal in-JVM deploy-facade.")
public class WorkflowDeployController {

    private final WorkflowDeployService workflowDeployService;

    @Operation(
            summary = "Deploy a BPMN 2.0 XML resource",
            description = "Deploys the given XML under the given process key; the engine auto-bumps version.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Invalid BPMN XML, rejected by the engine")
            }
    )
    @PostMapping
    public ResponseEntity<Object> deploy(@RequestBody WorkflowDeployRequest request) {
        ProcessDefinitionViewDto result = workflowDeployService.deploy(
                request.getKey(), request.getName(), request.getBpmnXml(), request.getOriginalKey());
        return ResponseBuilder.ok(result);
    }

    @Operation(
            summary = "List latest process definitions",
            description = "Lists the latest deployed version of every process definition key.",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @GetMapping("/definitions")
    public ResponseEntity<Object> listDefinitions() {
        List<ProcessDefinitionViewDto> definitions = workflowDeployService.listLatestDefinitions();
        return ResponseBuilder.ok(definitions);
    }

    @Operation(
            summary = "Get BPMN XML for a process definition",
            description = "Reads the BPMN 2.0 XML for a given definition id.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.NOT_FOUND, description = "Definition or its BPMN model not found")
            }
    )
    @GetMapping("/definitions/{id}/xml")
    public ResponseEntity<Object> getDefinitionXml(
            @Parameter(description = "Process definition id")
            @PathVariable("id") String definitionId) {
        String xml = workflowDeployService.getDefinitionXml(definitionId);
        if (xml == null) {
            return ResponseBuilder.notFound();
        }
        return ResponseBuilder.ok(xml);
    }
}
