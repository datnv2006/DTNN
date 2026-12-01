package com.fis.jobrunr.controller;

import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import com.fis.jobrunr.entity.ThreadApp;
import com.fis.jobrunr.entity.ThreadGroup;
import com.fis.jobrunr.entity.ThreadManagement;
import com.fis.jobrunr.model.request.ThreadManagementRequest;
import com.fis.jobrunr.model.request.ThreadGroupRequest;
import com.fis.jobrunr.model.request.ThreadAppRequest;
import com.fis.jobrunr.model.response.ThreadGroupResponse;
import com.fis.jobrunr.service.JobService;
import com.fis.jobrunr.service.ThreadAppService;
import com.fis.jobrunr.service.ThreadGroupService;
import com.fis.jobrunr.service.ThreadManagementService;
import com.fis.jobrunr.util.DateTimeUtils;
import com.fis.jobrunr.util.StringUtils;
import com.fis.security.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;


@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/thread-management")
@Tag(name = "Thread Management", description = "Manage threads")
public class ThreadManagementController {

    final ThreadManagementService threadManagementService;
    final ThreadGroupService threadGroupService;
    final ThreadAppService threadAppService;
    private final MessageHelper messageHelper;
    private final JobService jobService;

    @Operation(summary = "Get All Threads")
    @GetMapping("/get-all")
    public ResponseEntity<Object> getAll() {
            return ResponseBuilder.ok(threadManagementService.findAll());
    }

    @Operation(summary = "Get Threads by Group ID")
    @GetMapping({"/get-by-group-id", "/get-by-group-id/{id}"})
    public ResponseEntity<Object> getByGroupId(@Nullable @PathVariable("id") UUID id) {

            if (id == null) {
                return ResponseBuilder.ok(threadManagementService.findAll());
            }
            List<UUID> ids = threadGroupService.getFlatGroupIDsRecursive(id);
            return ResponseBuilder.ok(threadManagementService.findAllByGroupIdIn(ids));

    }

    @Operation(summary = "Create Threads")
    @PostMapping("/create")
    public ResponseEntity<Object> create(@Valid @RequestBody ThreadManagementRequest body) {
        if (body.id() != null && threadManagementService.findById(body.id()).isPresent()) {
            throw new ValidationException(messageHelper.getMessage("jobrunr.msg.entityIsExist", body.id()));
        }
        String user = SecurityUtils.getUsername();
        ThreadManagement entity = ThreadManagement.builder()
                    .id(StringUtils.defaultIfNull(body.id(), UUID.randomUUID().toString()))
                    .name(body.name())
                    .scheduleType(body.scheduleType())
                    .scheduleValue(body.scheduleValue())
                    .className(body.className())
                    .autoStart(body.autoStart())
                    .params(body.params())
                    .status(body.status())
                    .shedLock(body.shedLock())
                    .lockAtLeast(body.lockAtLeast())
                    .lockAtMost(body.lockAtMost())
                    .description(body.description())
                    .groupId(body.groupId())
                    .appId(body.appId())
                    .createdTime(LocalDateTime.now(DateTimeUtils.DEFAULT_ZONE))
                    .createdUser(user)
                    .updatedTime(LocalDateTime.now(DateTimeUtils.DEFAULT_ZONE))
                    .updatedUser(user)
                    .build();
            return ResponseBuilder.ok(threadManagementService.save(entity));

    }

    @Operation(summary = "Update Threads")
    @PostMapping("/update")
    public ResponseEntity<Object> update(@Valid @RequestBody ThreadManagementRequest body) {

        ThreadManagement entity = threadManagementService.findById(body.id())
                .orElseThrow(()->new ValidationException(messageHelper.getMessage("jobrunr.msg.entityIsNotExist", body.id())));

        String user = SecurityUtils.getUsername();
            entity.setName(body.name());
            entity.setScheduleType(body.scheduleType());
            entity.setScheduleValue(body.scheduleValue());
            entity.setClassName(body.className());
            entity.setAutoStart(body.autoStart());
            entity.setParams(body.params());
            entity.setStatus(body.status());
            entity.setShedLock(body.shedLock());
            entity.setLockAtLeast(body.lockAtLeast());
            entity.setLockAtMost(body.lockAtMost());
            entity.setDescription(body.description());
            entity.setGroupId(body.groupId());
            entity.setAppId(body.appId());
            entity.setUpdatedTime(LocalDateTime.now(DateTimeUtils.DEFAULT_ZONE));
            entity.setUpdatedUser(user);
            return ResponseBuilder.ok(threadManagementService.save(entity));

    }

    @Operation(summary = "Delete ThreadManagement by ID")
    @PostMapping("/delete/{id}")
    public ResponseEntity<Object> deleteById(@PathVariable("id") String id) {
            jobService.deleteThreadAndJob(id);
            return ResponseBuilder.ok();

    }

    @Operation(summary = "Get Groups By Tree", description = """
            Result returns subsystem and group tree.
            First node (level 1) is active subsystems list.
            Subsequent child nodes (from level 2) are groups and subgroups belonging to the subsystem.
            """)
    @GetMapping("/group/get-tree")
    public ResponseEntity<Object> getGroupByTree() {
            List<ThreadGroupResponse> groups = new ArrayList<>();
            List<ThreadApp> apps = threadAppService.getByStatus(1);
            apps.forEach(app -> {
                ThreadGroupResponse groupResponse = new ThreadGroupResponse(
                        app.getId(),
                        app.getCode(), app.getName(), app.getStatus(), null,
                        threadGroupService.getGroupRecursive(app.getId())
                );
                groups.add(groupResponse);
            });
            return ResponseBuilder.ok(groups);

    }

    @Operation(summary = "Get Groups By Flat", description = """
            Result returns subsystem and group list.
            First node (parent_id null) is active subsystems list.
            Subsequent child nodes are groups and subgroups belonging to the subsystem.
            """)
    @GetMapping("/group/get-flat")
    public ResponseEntity<Object> getGroupByFlat() {
            List<ThreadGroup> groups = new ArrayList<>();
            List<ThreadApp> apps = threadAppService.getByStatus(1);
            groups.addAll(apps.stream().map(app -> new ThreadGroup(
                    app.getId(),
                    app.getCode(), app.getName(), app.getStatus(), null
            )).toList());
            groups.addAll(threadGroupService.findAllByStatus(1));
            return ResponseBuilder.ok(groups);

    }

    @Operation(summary = "Save Groups")
    @PostMapping("/group/save")
    public ResponseEntity<Object> saveGroup(@Valid @RequestBody ThreadGroupRequest request) {
            return ResponseBuilder.ok(threadGroupService.saveFromRequest(request));
    }

    @Operation(summary = "Delete Group by ID")
    @PostMapping("/group/delete/{id}")
    public ResponseEntity<Object> deleteGroupById(@PathVariable("id") UUID id) {

            threadGroupService.deleteGroupById(id);
            return ResponseBuilder.ok(messageHelper.getMessage("jobrunr.msg.deleteSuccess"));

    }

    @Operation(summary = "Get active Apps")
    @GetMapping("/app/get-active")
    public ResponseEntity<Object> getActiveApp() {
            return ResponseBuilder.ok(threadAppService.getByStatus(1));
    }

    @Operation(summary = "Save Apps")
    @PostMapping("/app/save")
    public ResponseEntity<Object> saveApp(@Valid @RequestBody ThreadAppRequest request) {
            return ResponseBuilder.ok(threadAppService.saveFromRequest(request));
    }

    @Operation(summary = "Save App by ID")
    @PostMapping("/app/delete/{id}")
    public ResponseEntity<Object> deleteAppById(@PathVariable("id") UUID id) {
            threadAppService.deleteById(id);
            return ResponseBuilder.ok(messageHelper.getMessage("jobrunr.msg.success"));
    }

}
