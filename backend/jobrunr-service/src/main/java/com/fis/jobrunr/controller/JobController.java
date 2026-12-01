package com.fis.jobrunr.controller;

import com.fis.common.constants.DateTimeConstants;
import com.fis.common.util.DateTimeUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import com.fis.jobrunr.model.request.JobRequest;
import com.fis.jobrunr.service.JobService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;



@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/job")
@Tag(name = "Job", description = "Manage system jobs")
public class JobController {

    private static final String JOB_RECURRED_SUCCESS_MESSAGE_KEY = "jobrunr.msg.jobRecurredSuccess";
    private static final String JOB_ENQUEUED_SUCCESS_MESSAGE_KEY = "jobrunr.msg.jobEnqueuedSuccess";
    
    private final JobService jobService;
    private final MessageHelper messageHelper;
    
    @Operation(summary = "Delete job by job-id/thread-id")
    @DeleteMapping("/{id}")
    public ResponseEntity<Object> deleteJobById(@PathVariable("id") String id) {
            jobService.deleteJob(id);
            return ResponseBuilder.ok(messageHelper.getMessage("jobrunr.msg.jobDeletedSuccess"));

    }

    @Operation(summary = "Delete job by app-id or group-id")
    @PostMapping("/delete-all-job/{group-id}")
    public ResponseEntity<Object> deleteAllJob(@PathVariable("group-id") String groupId) {

            jobService.deleteAllJob(groupId);
            return ResponseBuilder.ok(messageHelper.getMessage("jobrunr.msg.jobDeletedSuccess"));

    }

    @Operation(summary = "Recurring job by thread-id")
    @GetMapping("/recurring/{thread-id}")
    public ResponseEntity<Object> recurringJob(@PathVariable("thread-id") String threadId) {

            jobService.recurringJob(threadId);
            return ResponseBuilder.ok(messageHelper.getMessage(JOB_RECURRED_SUCCESS_MESSAGE_KEY));

    }

    @Operation(summary = "Recurring job by group-id or app-id")
    @GetMapping("/recurring-all/{group-id}")
    public ResponseEntity<Object> recurringAllJob(@PathVariable("group-id") String groupId) {

            jobService.recurringAllJob(groupId);
            return ResponseBuilder.ok(messageHelper.getMessage(JOB_RECURRED_SUCCESS_MESSAGE_KEY));

    }

    @Operation(summary = "Recurring job by thread-id and request object")
    @PostMapping("/recurring/{thread-id}")
    public ResponseEntity<Object> recurringJob(@PathVariable("thread-id") String threadId,
                                          @Valid @RequestBody JobRequest jobRequest) {
            jobService.recurringJob(threadId, jobRequest);
            return ResponseBuilder.ok(messageHelper.getMessage(JOB_RECURRED_SUCCESS_MESSAGE_KEY));
    }

    @Operation(summary = "Enqueueing job by thread-id")
    @GetMapping("/enqueueing/{thread-id}")
    public ResponseEntity<Object> enqueueingJob(@PathVariable("thread-id") String threadId) {
            jobService.enqueueingJob(threadId);
            return ResponseBuilder.ok(messageHelper.getMessage(JOB_ENQUEUED_SUCCESS_MESSAGE_KEY));
    }

    @Operation(summary = "Enqueueing job by thread name")
    @GetMapping("/enqueueing-by-name/{thread-name}")
    public ResponseEntity<Object> enqueueingJobByName(@PathVariable("thread-name") String threadName) {
            jobService.enqueueingJobByName(threadName);
            return ResponseBuilder.ok(messageHelper.getMessage(JOB_ENQUEUED_SUCCESS_MESSAGE_KEY));
    }

    @Operation(summary = "Enqueueing job by group-id or app-id")
    @GetMapping("/enqueueing-all/{group-id}")
    public ResponseEntity<Object> enqueueingAllJob(@PathVariable("group-id") String groupId) {
            jobService.enqueueingAllJob(groupId);
            return ResponseBuilder.ok(messageHelper.getMessage(JOB_ENQUEUED_SUCCESS_MESSAGE_KEY));

    }

    @Operation(summary = "Scheduling job by thread-id and ISO-8601 datetime")
    @GetMapping("/scheduling/{thread-id}")
    public ResponseEntity<Object> schedulingJob(@PathVariable("thread-id") String threadId,
                                           @RequestParam("when") String when) {
        Instant instant = DateTimeUtils.toInstant(when, DateTimeConstants.FORMAT_DATE_TIME_SLASH_24H);
            jobService.schedulingJob(threadId, instant);
            return ResponseBuilder.ok(messageHelper.getMessage("jobrunr.msg.jobScheduledSuccess"));

    }
}
