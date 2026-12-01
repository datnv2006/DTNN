package com.fis.audit.controller;

import com.fis.audit.dto.AuditClientAppDto;
import com.fis.audit.model.request.AuditClientAppFilterRequest;
import com.fis.audit.service.AuditClientAppService;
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

/**
 * Danh mục ứng dụng được phép đẩy vết thay đổi dữ liệu qua Kafka (AUDIT_CLIENT_APP).
 * Bật cùng cờ {@code audit.api.enabled} với {@link AuditLogController} / {@link AuditConfigController}.
 *
 * <p>⚠️ Thêm/ngừng app ở đây quyết định bản tin nào được ghi, bản tin nào vào DLQ — route phải siết
 * ở gateway cho nhóm quản trị như {@code /log/**}.</p>
 *
 * @since 16/10/2026
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/audit-client-app")
@ConditionalOnProperty(prefix = "audit.api", name = "enabled", havingValue = "true")
@Tag(name = "AuditClientAppController", description = "Ứng dụng được phép đẩy vết thay đổi dữ liệu")
public class AuditClientAppController {

    private final AuditClientAppService service;
    private final MessageHelper messageHelper;

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm ứng dụng ghi vết (từ khóa mã/tên, trạng thái)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<AuditClientAppFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }

    @GetMapping("/list")
    @Operation(summary = "Toàn bộ ứng dụng (kể cả đã ngừng) cho ô chọn")
    public ResponseEntity<Object> listAll() {
        return ResponseBuilder.ok(service.listAll());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết ứng dụng ghi vết")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(service.getById(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm ứng dụng ghi vết")
    public ResponseEntity<Object> create(@RequestBody AuditClientAppDto dto) {
        return ResponseBuilder.ok(service.create(dto));
    }

    @PutMapping("/update/{id}")
    @Operation(summary = "Sửa ứng dụng ghi vết (không đổi được mã)")
    public ResponseEntity<Object> update(@PathVariable Long id, @RequestBody AuditClientAppDto dto) {
        return ResponseBuilder.ok(service.update(id, dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Ngừng ứng dụng ghi vết (xoá mềm, STATUS=0)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseBuilder.ok(messageHelper.getMessage("auditClientApp.delete.success"));
    }
}
