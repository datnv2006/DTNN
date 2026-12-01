package com.fis.report.controller;

import com.fis.core.http.ResponseBuilder;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.dto.ReportTemplateDto;
import com.fis.report.service.ReportTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/report-template")
@Tag(name = "ReportTemplateController", description = "Quản lý template biến thể của báo cáo")
public class ReportTemplateController {

    private final ReportTemplateService service;
    private final FunctionPermissionService permissionService;
    private static final String FUNC = "REPORT_MANAGEMENT";

    @GetMapping("/by-report/{reportConfigId}")
    @Operation(summary = "Danh sách template của báo cáo")
    public ResponseEntity<Object> listByReport(@PathVariable Long reportConfigId) {
        return ResponseBuilder.ok(service.listByReport(reportConfigId));
    }

    @GetMapping("/{id}/template")
    @Operation(summary = "Lấy nội dung JRXML của template")
    public ResponseEntity<Object> template(@PathVariable Long id) {
        String content = service.getDesignTemplate(id);
        return ResponseBuilder.ok(Map.of("designTemplate", content != null ? content : ""));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm template")
    public ResponseEntity<Object> create(@RequestBody ReportTemplateDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.create(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật template")
    public ResponseEntity<Object> update(@RequestBody ReportTemplateDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa template (xóa mềm)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        permissionService.require(FUNC);
        service.softDelete(id);
        return ResponseBuilder.ok(null, "Xóa thành công");
    }
}
