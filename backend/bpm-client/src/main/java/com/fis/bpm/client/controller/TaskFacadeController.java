package com.fis.bpm.client.controller;

import com.fis.bpm.client.config.BpmRestClientConfig;
import com.fis.bpm.client.dto.TaskSearchResultDto;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.model.request.TaskFacadeClaimRequest;
import com.fis.bpm.client.model.request.TaskFacadeCompleteRequest;
import com.fis.bpm.client.model.request.TaskFacadeSearchRequest;
import com.fis.bpm.client.service.TaskFacadeService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Proxy controller exposing bpm-service's task-facade ({@code /bpm/task/*}) through the
 * bpm-client SDK, so consumers (business-service) use the same controller/service pattern
 * as the other BPM proxies. This is the engine layer for the co-sign feature (phase-06a) —
 * no consensus gate here; the caller (business-service) must enforce it before calling
 * {@code complete}. See phase-06-cosign-task-facade.md.
 *
 * @author system
 * @since 2026-07-06
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/bpm/task-facade")
@ConditionalOnBean(BpmRestClientConfig.class)
@Tag(name = "BPM Task Facade Proxy", description = "Proxy for bpm-service's internal in-JVM task-facade.")
public class TaskFacadeController {

    private final TaskFacadeService taskFacadeService;

    @Operation(
            summary = "Search tasks",
            description = "Searches tasks by assignee/candidateUser/candidateGroups/businessKey, paged.",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @PostMapping("/search")
    public ResponseEntity<Object> searchTasks(@RequestBody TaskFacadeSearchRequest request) {
        TaskSearchResultDto result = taskFacadeService.searchTasks(request.getFilter(), request.getPage(), request.getSize());
        return ResponseBuilder.ok(result);
    }

    @Operation(
            summary = "Get a task by id",
            description = "Returns the task view, or 404 if no such runtime task exists.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.NOT_FOUND, description = "Task not found")
            }
    )
    @GetMapping("/{id}")
    public ResponseEntity<Object> getTask(
            @Parameter(description = "Flowable task id")
            @PathVariable("id") String taskId) {
        TaskViewDto view = taskFacadeService.getTask(taskId);
        if (view == null) {
            return ResponseBuilder.notFound();
        }
        return ResponseBuilder.ok(view);
    }

    @Operation(
            summary = "Get the active task of a business record",
            description = "Resolves the active process instance by businessKey, then its current active "
                    + "user task (candidateGroups populated). Returns 404 if no active instance/task exists.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.NOT_FOUND, description = "No active instance/task for this businessKey")
            }
    )
    @GetMapping("/active-by-business-key")
    public ResponseEntity<Object> activeTaskByBusinessKey(
            @Parameter(description = "Business key, convention {entityType}:{entityId}")
            @RequestParam(name = "businessKey") String businessKey) {
        TaskViewDto view = taskFacadeService.activeTaskByBusinessKey(businessKey);
        if (view == null) {
            return ResponseBuilder.notFound();
        }
        return ResponseBuilder.ok(view);
    }

    @Operation(
            summary = "List candidate groups of a task",
            description = "Returns the candidate group ids configured on the task (BPMN candidateGroups).",
            responses = @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK)
    )
    @GetMapping("/{id}/candidate-groups")
    public ResponseEntity<Object> candidateGroups(
            @Parameter(description = "Flowable task id")
            @PathVariable("id") String taskId) {
        List<String> groups = taskFacadeService.candidateGroups(taskId);
        return ResponseBuilder.ok(groups);
    }

    @Operation(
            summary = "Claim a task",
            description = "Assigns the task to the given userId.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Task not found or already claimed by someone else")
            }
    )
    @PostMapping("/{id}/claim")
    public ResponseEntity<Object> claim(
            @Parameter(description = "Flowable task id")
            @PathVariable("id") String taskId,
            @RequestBody TaskFacadeClaimRequest request) {
        taskFacadeService.claim(taskId, request.getUserId());
        return ResponseBuilder.ok();
    }

    @Operation(
            summary = "Complete a task",
            description = "Completes the task with the given process variables. No consensus/permission "
                    + "gate is applied here — the caller must enforce it before calling.",
            responses = {
                    @ApiResponse(responseCode = ResponseCode.OK, description = ResponseDescription.OK),
                    @ApiResponse(responseCode = ResponseCode.BAD_REQUEST, description = "Task not found or already completed")
            }
    )
    @PostMapping("/{id}/complete")
    public ResponseEntity<Object> complete(
            @Parameter(description = "Flowable task id")
            @PathVariable("id") String taskId,
            @RequestBody TaskFacadeCompleteRequest request) {
        taskFacadeService.complete(taskId, request.getVariables());
        return ResponseBuilder.ok();
    }
}
