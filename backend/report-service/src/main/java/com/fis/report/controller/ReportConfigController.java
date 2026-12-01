package com.fis.report.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.dto.ReportConfigDto;
import com.fis.report.model.request.ReportConfigFilterRequest;
import com.fis.report.service.ReportConfigService;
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
@RequestMapping("/report-config")
@Tag(name = "ReportConfigController", description = "Quản lý cấu hình báo cáo")
public class ReportConfigController {

    private final ReportConfigService service;
    private final FunctionPermissionService permissionService;
    private static final String FUNC = "REPORT_MANAGEMENT";

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm báo cáo")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<ReportConfigFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết báo cáo (kèm JRXML)")
    public ResponseEntity<Object> detail(@PathVariable Long id) {
        return ResponseBuilder.ok(service.getDetail(id));
    }

    @GetMapping("/{id}/template")
    @Operation(summary = "Lấy nội dung JRXML của báo cáo")
    public ResponseEntity<Object> template(@PathVariable Long id) {
        return ResponseBuilder.ok(Map.of("designTemplate", service.getTemplate(id) != null ? service.getTemplate(id) : ""));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới báo cáo")
    public ResponseEntity<Object> create(@RequestBody ReportConfigDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.create(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật báo cáo")
    public ResponseEntity<Object> update(@RequestBody ReportConfigDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa báo cáo (xóa mềm)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        permissionService.require(FUNC);
        service.softDelete(id);
        return ResponseBuilder.ok(null, "Xóa thành công");
    }

    @GetMapping("/options")
    @Operation(summary = "Danh sách báo cáo đang hoạt động (dropdown)")
    public ResponseEntity<Object> options() {
        return ResponseBuilder.ok(service.getOptions());
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Lịch sử thay đổi cấu hình báo cáo")
    public ResponseEntity<Object> history(@PathVariable Long id) {
        return ResponseBuilder.ok(service.getHistory(id));
    }
}
