package com.fis.category.controller;

import com.fis.category.dto.DataPermissionAssignmentDto;
import com.fis.category.model.request.DataPermissionAssignmentFilterRequest;
import com.fis.category.service.DataPermissionAssignmentService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * @author system
 * @since 2026-08-04
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/data-permission-assignment")
@Tag(name = "DataPermissionAssignmentController", description = "Gán rule phân quyền dữ liệu cho GLOBAL/USER")
public class DataPermissionAssignmentController {

    private final DataPermissionAssignmentService assignmentService;

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết assignment")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(assignmentService.getAssignmentById(id));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm assignment (phân trang)")
    public ResponseEntity<Object> search(
            @RequestBody SearchRequest<DataPermissionAssignmentFilterRequest> request) {
        return ResponseBuilder.ok(assignmentService.searchAssignments(request));
    }

    @PostMapping("/create")
    @Operation(summary = "Gán rule cho GLOBAL/USER")
    public ResponseEntity<Object> create(@RequestBody DataPermissionAssignmentDto dto) {
        return ResponseBuilder.ok(assignmentService.addNewAssignment(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật assignment")
    public ResponseEntity<Object> update(@RequestBody DataPermissionAssignmentDto dto) {
        return ResponseBuilder.ok(assignmentService.updateAssignment(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa assignment")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        assignmentService.deleteAssignment(id);
        return ResponseBuilder.ok();
    }

    @PutMapping("/toggle-status/{id}")
    @Operation(summary = "Bật/tắt assignment")
    public ResponseEntity<Object> toggleStatus(@PathVariable Long id) {
        return ResponseBuilder.ok(assignmentService.toggleStatus(id));
    }

    @GetMapping("/resolve")
    @Operation(summary = "Rule hiệu lực của 1 user cho 1 bảng — dùng để đối chiếu khi rule không ăn")
    public ResponseEntity<Object> resolve(@RequestParam String entityName,
                                          @RequestParam(required = false) String userId) {
        return ResponseBuilder.ok(assignmentService.resolveEffectiveRules(entityName, userId));
    }
}
