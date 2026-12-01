package com.fis.category.controller;

import com.fis.category.dto.DataPermissionRuleDto;
import com.fis.category.model.request.DataPermissionRuleFilterRequest;
import com.fis.category.service.DataPermissionRuleService;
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
@RequestMapping("/data-permission-rule")
@Tag(name = "DataPermissionRuleController", description = "Cấu hình rule phân quyền dữ liệu (row-level)")
public class DataPermissionRuleController {

    private final DataPermissionRuleService ruleService;

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết rule")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(ruleService.getRuleById(id));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm rule (phân trang)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<DataPermissionRuleFilterRequest> request) {
        return ResponseBuilder.ok(ruleService.searchRules(request));
    }

    @PostMapping("/create")
    @Operation(summary = "Tạo rule")
    public ResponseEntity<Object> create(@RequestBody DataPermissionRuleDto dto) {
        return ResponseBuilder.ok(ruleService.addNewRule(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật rule")
    public ResponseEntity<Object> update(@RequestBody DataPermissionRuleDto dto) {
        return ResponseBuilder.ok(ruleService.updateRule(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa rule (chặn nếu còn assignment tham chiếu)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        ruleService.deleteRule(id);
        return ResponseBuilder.ok();
    }

    @PutMapping("/toggle-status/{id}")
    @Operation(summary = "Bật/tắt rule — cách rollback enforcement không cần deploy")
    public ResponseEntity<Object> toggleStatus(@PathVariable Long id) {
        return ResponseBuilder.ok(ruleService.toggleStatus(id));
    }

    @GetMapping("/by-entity/{entityName}")
    @Operation(summary = "Rule đang hoạt động của 1 bảng (dropdown khi gán)")
    public ResponseEntity<Object> getByEntity(@PathVariable String entityName) {
        return ResponseBuilder.ok(ruleService.getActiveRulesByEntity(entityName));
    }

    @GetMapping("/scoped-entities")
    @Operation(summary = "Các bảng ĐANG bị enforce (có rule status=1)")
    public ResponseEntity<Object> scopedEntities() {
        return ResponseBuilder.ok(ruleService.getScopedEntities());
    }

    @GetMapping("/entity-tables")
    @Operation(summary = "Danh sách bảng hợp lệ để khai rule (lấy từ metadata JPA)")
    public ResponseEntity<Object> entityTables() {
        return ResponseBuilder.ok(ruleService.getAllowedEntityTables());
    }

    @GetMapping("/entity-columns/{entityName}")
    @Operation(summary = "Danh sách cột của 1 bảng để build query")
    public ResponseEntity<Object> entityColumns(@PathVariable String entityName) {
        return ResponseBuilder.ok(ruleService.getEntityColumns(entityName));
    }
}
