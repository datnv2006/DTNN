package com.fis.report.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.report.model.request.ReportExportHistoryFilterRequest;
import com.fis.report.service.execution.ReportOfflineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** Lịch sử / hàng đợi xuất báo cáo offline. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/report-history")
@Tag(name = "ReportHistoryController", description = "Lịch sử báo cáo (xuất offline)")
public class ReportHistoryController {

    private final ReportOfflineService offlineService;

    @PostMapping("/search")
    @Operation(summary = "Tra cứu lịch sử xuất báo cáo")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<ReportExportHistoryFilterRequest> request) {
        return ResponseBuilder.ok(offlineService.search(request));
    }

    @GetMapping("/{id}/download")
    @Operation(summary = "Tải file kết quả của một lượt xuất offline (stream, không nạp cả file vào RAM)")
    public ResponseEntity<InputStreamResource> download(@PathVariable Long id) {
        ReportOfflineService.DownloadResult r = offlineService.download(id);
        ContentDisposition cd = ContentDisposition.attachment()
                .filename(r.fileName(), StandardCharsets.UTF_8).build();
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .contentType(MediaType.parseMediaType(r.mimeType()));
        if (r.size() != null && r.size() > 0) {
            builder.contentLength(r.size());
        }
        return builder.body(new InputStreamResource(r.stream()));
    }
}
