package com.fis.report.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.dto.ReportConnectionDto;
import com.fis.report.model.request.ReportConnectionFilterRequest;
import com.fis.report.service.ReportConnectionService;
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
@RequestMapping("/report-connection")
@Tag(name = "ReportConnectionController", description = "Quản lý kết nối CSDL nguồn")
public class ReportConnectionController {

    private final ReportConnectionService service;
    private final FunctionPermissionService permissionService;
    private static final String FUNC = "REPORT_CONNECTION";

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm kết nối")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<ReportConnectionFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết kết nối")
    public ResponseEntity<Object> detail(@PathVariable Long id) {
        return ResponseBuilder.ok(service.getDetail(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới kết nối")
    public ResponseEntity<Object> create(@RequestBody ReportConnectionDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.create(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật kết nối")
    public ResponseEntity<Object> update(@RequestBody ReportConnectionDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa kết nối (xóa mềm)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        permissionService.require(FUNC);
        service.softDelete(id);
        return ResponseBuilder.ok(null, "Xóa thành công");
    }

    @GetMapping("/options")
    @Operation(summary = "Danh sách kết nối đang hoạt động (dropdown)")
    public ResponseEntity<Object> options() {
        return ResponseBuilder.ok(service.getOptions());
    }

    @PostMapping("/test-connect")
    @Operation(summary = "Kiểm tra kết nối")
    public ResponseEntity<Object> testConnect(@RequestBody ReportConnectionDto dto) {
        permissionService.require(FUNC);
        service.testConnect(dto);
        return ResponseBuilder.ok(null, "Kết nối thành công");
    }
}
