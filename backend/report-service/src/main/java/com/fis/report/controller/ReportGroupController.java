package com.fis.report.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.dto.ReportGroupDto;
import com.fis.report.model.request.ReportGroupFilterRequest;
import com.fis.report.service.ReportGroupService;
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
@RequestMapping("/report-group")
@Tag(name = "ReportGroupController", description = "Quản lý nhóm báo cáo")
public class ReportGroupController {

    private final ReportGroupService service;
    private final FunctionPermissionService permissionService;
    private static final String FUNC = "REPORT_GROUP";

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm nhóm báo cáo")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<ReportGroupFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết nhóm báo cáo")
    public ResponseEntity<Object> detail(@PathVariable Long id) {
        return ResponseBuilder.ok(service.getDetail(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới nhóm báo cáo")
    public ResponseEntity<Object> create(@RequestBody ReportGroupDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.create(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật nhóm báo cáo")
    public ResponseEntity<Object> update(@RequestBody ReportGroupDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa nhóm báo cáo (xóa mềm)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        permissionService.require(FUNC);
        service.softDelete(id);
        return ResponseBuilder.ok(null, "Xóa thành công");
    }

    @GetMapping("/options")
    @Operation(summary = "Danh sách nhóm báo cáo đang hoạt động (dropdown)")
    public ResponseEntity<Object> options() {
        return ResponseBuilder.ok(service.getOptions());
    }
}
