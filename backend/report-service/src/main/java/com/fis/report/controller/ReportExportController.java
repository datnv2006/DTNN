package com.fis.report.controller;

import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.dto.OfflineExportRequest;
import com.fis.report.dto.ReportFormDto;
import com.fis.report.entity.ReportConfig;
import com.fis.report.model.ExportFormat;
import com.fis.report.service.ReportGroupService;
import com.fis.report.service.ReportParameterService;
import com.fis.report.service.execution.ReportExecutionService;
import com.fis.report.service.execution.ReportOfflineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Endpoint thực thi/xuất báo cáo theo MÃ (dùng chung viewer N-S và service nghiệp vụ E-W).
 * Không sinh route riêng cho từng báo cáo — mã báo cáo là tham số đường dẫn.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/report-export")
@Tag(name = "ReportExportController", description = "Thực thi / xuất báo cáo theo mã")
public class ReportExportController {
    private final com.fis.report.service.impl.ReportPreviewService previewService;

    private final ReportExecutionService executionService;
    private final ReportParameterService parameterService;
    private final ReportOfflineService offlineService;
    private final ReportGroupService reportGroupService;
    private final FunctionPermissionService permissionService;
    private final MessageHelper messageHelper;

    @GetMapping("/{code}/params")
    @Operation(summary = "Định nghĩa form tham số + cờ xuất của báo cáo (để dựng form động)")
    public ResponseEntity<Object> params(@PathVariable String code) {
        permissionService.require(code);
        ReportConfig r = executionService.getActiveReportByCode(code);
        ReportFormDto dto = ReportFormDto.builder()
                .reportConfigId(r.getReportConfigId()).code(r.getCode()).name(r.getName()).labelWidth(r.getLabelWidth())
                .apiCallable(r.getApiCallable())
                .exportOnline(r.getExportOnline()).exportOffline(r.getExportOffline()).viewExport(r.getViewExport())
                .exportPdf(r.getExportPdf()).exportExcel(r.getExportExcel()).exportXls(r.getExportXls())
                .exportDoc(r.getExportDoc()).exportCsv(r.getExportCsv())
                .scriptValidate(r.getScriptValidate())
                .groupPath(reportGroupService.getPath(r.getReportGroupId()))
                .params(parameterService.listByReport(r.getReportConfigId()))
                .build();
        return ResponseBuilder.ok(dto);
    }

    @PostMapping("/{code}/refresh-by/{paramCode}")
    @Operation(summary = "Nạp option động cho tham số (refresh-by) từ nguồn API")
    public ResponseEntity<Object> refreshBy(@PathVariable String code,
                                            @PathVariable String paramCode,
                                            @RequestBody(required = false) Map<String, Object> currentValues) {
        permissionService.require(code);
        return ResponseBuilder.ok(executionService.fetchParamOptions(code, paramCode, currentValues));
    }

    @PostMapping("/{code}/online")
    @Operation(summary = "Xem báo cáo online (PDF inline)")
    public ResponseEntity<byte[]> online(@PathVariable String code, @RequestBody(required = false) Map<String, Object> params) {
        permissionService.require(code);
        ReportConfig r = executionService.getActiveReportByCode(code);
        requireFlag(r.getViewExport(), "reportExport.validation.onlineNotAllowed");
        ReportExecutionService.ExportResult result = previewService.export(code, params, ExportFormat.PDF);
        return fileResponse(result, false);
    }

    @PostMapping("/{code}/offline")
    @Operation(summary = "Đưa yêu cầu xuất offline vào hàng đợi (kèm ghi chú, trả bản ghi lịch sử)")
    public ResponseEntity<Object> offline(@PathVariable String code,
                                          @RequestParam(defaultValue = "pdf") String format,
                                          @RequestBody(required = false) OfflineExportRequest request) {
        permissionService.require(code);
        ExportFormat fmt = resolveFormat(format);
        ReportConfig r = executionService.getActiveReportByCode(code);
        requireFlag(exportFlag(r, fmt), "reportExport.validation.formatNotAllowed", fmt.ext());
        Map<String, Object> params = request != null ? request.getParams() : null;
        String note = request != null ? request.getNote() : null;
        return ResponseBuilder.ok(offlineService.enqueue(code, fmt, params, note));
    }

    @PostMapping("/{code}/{format}")
    @Operation(summary = "Xuất báo cáo ra file (pdf/xlsx/xls/docx/csv)")
    public ResponseEntity<byte[]> exportFile(@PathVariable String code,
                                             @PathVariable String format,
                                             @RequestBody(required = false) Map<String, Object> params) {
        permissionService.require(code);
        ExportFormat fmt = resolveFormat(format);
        ReportConfig r = executionService.getActiveReportByCode(code);
        requireFlag(exportFlag(r, fmt), "reportExport.validation.formatNotAllowed", fmt.ext());
        ReportExecutionService.ExportResult result = previewService.export(code, params, fmt);
        return fileResponse(result, true);
    }

    private ResponseEntity<byte[]> fileResponse(ReportExecutionService.ExportResult result, boolean attachment) {
        ContentDisposition cd = (attachment ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(result.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .contentType(MediaType.parseMediaType(result.mimeType()))
                .body(result.content());
    }

    private static Integer exportFlag(ReportConfig r, ExportFormat fmt) {
        return switch (fmt) {
            case PDF -> r.getExportPdf();
            case XLSX -> r.getExportExcel();
            case XLS -> r.getExportXls();
            case DOCX -> r.getExportDoc();
            case CSV -> r.getExportCsv();
            case HTML -> r.getViewExport();
        };
    }

    /** HTML không phải định dạng tải về — chỉ dùng nội bộ cho xem trước. */
    private ExportFormat resolveFormat(String format) {
        ExportFormat fmt = ExportFormat.fromString(format);
        if (fmt == null || fmt == ExportFormat.HTML) {
            throw new ValidationException(
                    messageHelper.getMessage("reportExport.validation.formatInvalid", format));
        }
        return fmt;
    }

    private void requireFlag(Integer flag, String messageKey, Object... args) {
        if (flag == null || flag != 1) {
            throw new ValidationException(messageHelper.getMessage(messageKey, args));
        }
    }
}
