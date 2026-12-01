package com.fis.audit.controller;

import com.fis.audit.dto.AuditConfigDto;
import com.fis.audit.model.request.AuditConfigFilterRequest;
import com.fis.audit.service.AuditConfigService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controller REST cho cấu hình bật/tắt audit theo bảng (AUDIT_CONFIG) - màn S11.
 * Controller mỏng: điều hướng sang {@link AuditConfigService}, dựng response qua {@link ResponseBuilder};
 * không chứa business logic/try-catch (đã có GlobalExceptionHandler).
 *
 * <p>Đặt trong {@code fis-audit} — cạnh entity {@code AuditConfig}, {@code AuditConfigRepository} và
 * {@code AuditToggleService} mà nó điều khiển. Bật ở service nào là do cấu hình
 * {@code audit.api.enabled=true}, không do vị trí file: mọi service đều component-scan
 * {@code com.fis.audit}, nên tách/gộp service về sau chỉ cần đổi cờ.</p>
 *
 * <p><b>Chỉ bật ở ĐÚNG MỘT service.</b> Redis SET {@code audit:enabled} là dùng chung nên bật nhiều
 * nơi vẫn chạy đúng, nhưng nhiều cửa vào cùng một cấu hình thì khó phân quyền và khó truy vết ai sửa.</p>
 *
 * <p>⚠️ Đổi cấu hình ở đây ảnh hưởng việc ghi vết của TOÀN BỘ service — <b>route phải được siết ở
 * gateway</b>, chỉ mở cho nhóm quản trị (4 service nghiệp vụ đặt {@code require-authentication: false},
 * xem CLAUDE.md §16b).</p>
 *
 * @author system
 * @since 2026-07-01
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/audit-config")
@ConditionalOnProperty(prefix = "audit.api", name = "enabled", havingValue = "true")
@Tag(name = "AuditConfigController", description = "Cấu hình bật/tắt ghi audit theo bảng (S11)")
public class AuditConfigController {

    private final AuditConfigService auditConfigService;
    private final MessageHelper messageHelper;

    /**
     * Tìm kiếm cấu hình audit có phân trang theo từ khóa (entityName/tableName) và công tắc tổng.
     */
    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm cấu hình audit")
    public ResponseEntity<Object> searchAuditConfigs(@RequestBody SearchRequest<AuditConfigFilterRequest> request) {
        return ResponseBuilder.ok(auditConfigService.searchAuditConfigs(request));
    }

    /**
     * Lưu cấu hình audit theo entity (upsert): tạo mới hoặc cập nhật + đồng bộ Redis.
     */
    @PostMapping("/save")
    @Operation(summary = "Lưu cấu hình audit (upsert theo entity)")
    public ResponseEntity<Object> saveAuditConfig(@RequestBody AuditConfigDto dto) {
        return ResponseBuilder.ok(auditConfigService.saveAuditConfig(dto));
    }

    /**
     * Cập nhật một cấu hình đã có theo {@code id} (bắt buộc tồn tại, không tự tạo mới như /save).
     */
    @PutMapping("/update/{id}")
    @Operation(summary = "Cập nhật cấu hình audit theo id")
    public ResponseEntity<Object> updateAuditConfig(@PathVariable Long id,
                                                    @RequestBody AuditConfigDto dto) {
        return ResponseBuilder.ok(auditConfigService.updateAuditConfig(id, dto));
    }

    /**
     * Xóa hẳn một cấu hình audit. Entity tương ứng NGỪNG ghi vết ngay sau khi Redis được nạp lại.
     */
    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa cấu hình audit (entity đó ngừng ghi vết)")
    public ResponseEntity<Object> deleteAuditConfig(@PathVariable Long id) {
        auditConfigService.deleteAuditConfig(id);
        return ResponseBuilder.ok(messageHelper.getMessage("auditConfig.delete.success"));
    }

    /**
     * Tên các bảng trong schema Oracle — đổ vào select box khi thêm cấu hình mới.
     *
     * <p>⚠️ Giá trị trả về là TÊN BẢNG, chỉ dùng cho trường {@code tableName} (hiển thị). Khóa so
     * khớp của listener là {@code entityName} = TÊN CLASS JPA, người dùng phải nhập riêng.</p>
     */
    @GetMapping("/tables")
    @Operation(summary = "Danh sách tên bảng trong schema (cho select box thêm mới)")
    public ResponseEntity<Object> getDatabaseTables() {
        return ResponseBuilder.ok(auditConfigService.getDatabaseTables());
    }

    /**
     * Bật/tắt công tắc tổng của một cấu hình audit (đảo 'Y' &lt;-&gt; 'N') + đồng bộ Redis.
     */
    @PutMapping("/toggle/{id}")
    @Operation(summary = "Bật/tắt công tắc audit theo bảng")
    public ResponseEntity<Object> toggleEnabled(@PathVariable Long id) {
        return ResponseBuilder.ok(auditConfigService.toggleEnabled(id));
    }

    /**
     * Lấy danh sách cấu hình đang bật audit ('Y').
     */
    @GetMapping("/active")
    @Operation(summary = "Lấy danh sách cấu hình audit đang bật")
    public ResponseEntity<Object> getEnabledConfigs() {
        return ResponseBuilder.ok(auditConfigService.getEnabledConfigs());
    }

    /**
     * Nạp lại Redis SET audit:enabled từ dữ liệu Oracle hiện tại.
     */
    @PutMapping("/refresh-cache")
    @Operation(summary = "Nạp lại cache audit:enabled")
    public ResponseEntity<Object> refreshCache() {
        auditConfigService.refreshEnabledCache();
        return ResponseBuilder.ok(messageHelper.getMessage("auditConfig.refreshCache.success"));
    }

    /**
     * Bật/tắt audit cho nhiều bản ghi cùng lúc (batch update).
     * Request body: { "ids": [1, 2, 3], "enabled": true }
     */
    @PostMapping("/bulk-update")
    @Operation(summary = "Bật/tắt audit cho nhiều bản ghi cùng lúc")
    public ResponseEntity<Object> bulkUpdate(@RequestBody BulkUpdateRequest request) {
        return ResponseBuilder.ok(auditConfigService.bulkUpdate(request.ids(), request.enabled()));
    }

    /**
     * DTO cho batch update request.
     */
    public record BulkUpdateRequest(List<Long> ids, boolean enabled) {}
}
