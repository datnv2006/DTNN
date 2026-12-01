package com.fis.report.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.dto.ReportApiDto;
import com.fis.report.model.request.ReportApiFilterRequest;
import com.fis.report.service.ReportApiService;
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

@RestController
@RequiredArgsConstructor
@RequestMapping("/report-api")
@Tag(name = "ReportApiController", description = "Quản lý nguồn API cấp dữ liệu tham số")
public class ReportApiController {

    private final ReportApiService service;
    private final FunctionPermissionService permissionService;
    private static final String FUNC = "REPORT_API_CONFIG";

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm nguồn API")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<ReportApiFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết nguồn API (kèm tham số)")
    public ResponseEntity<Object> detail(@PathVariable Long id) {
        return ResponseBuilder.ok(service.getDetail(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới nguồn API")
    public ResponseEntity<Object> create(@RequestBody ReportApiDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.create(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật nguồn API")
    public ResponseEntity<Object> update(@RequestBody ReportApiDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa nguồn API (xóa mềm)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        permissionService.require(FUNC);
        service.softDelete(id);
        return ResponseBuilder.ok(null, "Xóa thành công");
    }

    @GetMapping("/options")
    @Operation(summary = "Danh sách nguồn API đang hoạt động (dropdown)")
    public ResponseEntity<Object> options() {
        return ResponseBuilder.ok(service.getOptions());
    }
}
