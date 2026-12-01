package com.fis.report.controller;

import com.fis.core.http.ResponseBuilder;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.dto.ReportParameterDto;
import com.fis.report.service.ReportParameterService;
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

/**
 * Parameter designer — cấu hình tham số của báo cáo.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/report-parameter")
@Tag(name = "ReportParameterController", description = "Cấu hình tham số báo cáo")
public class ReportParameterController {

    private final ReportParameterService service;
    private final FunctionPermissionService permissionService;
    private static final String FUNC = "REPORT_MANAGEMENT";

    @GetMapping("/by-report/{reportConfigId}")
    @Operation(summary = "Danh sách tham số của báo cáo (kèm cấu hình API)")
    public ResponseEntity<Object> byReport(@PathVariable Long reportConfigId) {
        return ResponseBuilder.ok(service.listByReport(reportConfigId));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết tham số")
    public ResponseEntity<Object> detail(@PathVariable Long id) {
        return ResponseBuilder.ok(service.getDetail(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm tham số")
    public ResponseEntity<Object> create(@RequestBody ReportParameterDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.create(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật tham số (tự đổi chỗ nếu trùng vị trí)")
    public ResponseEntity<Object> update(@RequestBody ReportParameterDto dto) {
        permissionService.require(FUNC);
        return ResponseBuilder.ok(service.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa tham số (xóa mềm)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        permissionService.require(FUNC);
        service.softDelete(id);
        return ResponseBuilder.ok(null, "Xóa thành công");
    }

    @PostMapping("/check-position")
    @Operation(summary = "Kiểm tra trùng vị trí; trả reportParameterId đang chiếm chỗ (null nếu trống)")
    public ResponseEntity<Object> checkPosition(@RequestBody ReportParameterDto dto) {
        return ResponseBuilder.ok(Map.of("conflictParamId", java.util.Optional.ofNullable(service.checkPosition(dto)).orElse(-1L)));
    }

    @GetMapping("/refresh-by-options/{reportConfigId}")
    @Operation(summary = "Danh sách tham số khác của báo cáo (refresh-by)")
    public ResponseEntity<Object> refreshByOptions(@PathVariable Long reportConfigId) {
        return ResponseBuilder.ok(service.getRefreshByOptions(reportConfigId));
    }
}
