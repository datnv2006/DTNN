package com.fis.jobrunr.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.common.constants.DateTimeConstants;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.util.JsonUtils;
import com.fis.common.util.MapperUtils;
import com.fis.core.http.ResponseBuilder;
import com.fis.jobrunr.model.request.QueryJobRequest;
import com.fis.jobrunr.service.MonitorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.PostConstruct;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;
import java.util.List;


@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/monitor")
@Tag(name = "Monitor", description = "Jobs monitoring")
public class MonitorController {
    
    private final MonitorService monitorService;
    private ObjectMapper objectMapper;

    @PostConstruct
    public void init() {
        objectMapper = MapperUtils.createObjectMapper(true, true, DateTimeConstants.FORMAT_DATE_SLASH, DateTimeConstants.FORMAT_DATE_TIME_SLASH_24H);
    }

    
    @GetMapping("/dashboard")
    @Operation(summary = "Get dashboard")
    public ResponseEntity<Object> getDashboard() {
        return ResponseBuilder.ok(monitorService.getDashboard());
    }
    
    @PostMapping("/query-job")
    @Operation(summary = "Query thread's jobs")
    public ResponseEntity<Object> queryJob(@Valid @RequestBody SearchRequest<QueryJobRequest> request) throws SQLException {
        Object apiResponse = ResponseBuilder.ok(monitorService.queryJob(request)).getBody();

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonUtils.toJson(apiResponse, objectMapper));
    }
    
    @PostMapping("/find-recurring-jobs")
    @Operation(summary = "Query thread's jobs")
    public ResponseEntity<Object> findRecurringJobs(@Valid @RequestBody List<String> threadIds) {
        Object apiResponse = ResponseBuilder.ok(monitorService.getRecurringJobs(threadIds)).getBody();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(JsonUtils.toJson(apiResponse, objectMapper));
    }
}
