package com.fis.audit.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.audit.model.request.AuditLogFilterRequest;
import com.fis.audit.service.AuditLogQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API tra cứu lịch sử thay đổi dữ liệu - màn S11 (collection {@code table_log} + {@code column_log}).
 *
 * <p>Đặt cạnh document mà nó đọc, theo đúng khuôn của
 * {@link com.fis.logging.processor.controller.HttpExchangeLogController}: bật ở service nào là do
 * cấu hình {@code audit.api.enabled=true}, không do vị trí file. Service khác bật cũng đọc được
 * (cùng Mongo) nhưng không nên - mỗi nơi một cửa vào cùng một dữ liệu thì khó phân quyền.</p>
 *
 * <p>⚠️ Log chứa giá trị cũ/mới của từng cột, có thể lộ dữ liệu nhạy cảm — <b>route này phải được
 * siết ở gateway</b>, chỉ mở cho nhóm quản trị. 4 service nghiệp vụ đang đặt
 * {@code require-authentication: false} (xem CLAUDE.md §16b) nên KHÔNG dựa vào tầng service để chặn.</p>
 *
 * @since 2026-07-01
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/audit-log")
@ConditionalOnProperty(prefix = "audit.api", name = "enabled", havingValue = "true")
@Tag(name = "AuditLogController", description = "Tra cứu lịch sử thay đổi dữ liệu (S11)")
public class AuditLogController {

    private final AuditLogQueryService auditLogQueryService;

    /**
     * Tra cứu lịch sử thay đổi (mức bảng) có phân trang theo bộ lọc.
     *
     * <p>Body {@code SearchRequest<AuditLogFilterRequest>} theo đúng quy ước {@code POST /search}
     * của repo (page 1-based, sort trong body).</p>
     */
    @PostMapping("/search")
    @Operation(summary = "Tra cứu lịch sử thay đổi dữ liệu: bảng/entity, action, người thực hiện, khoảng thời gian, id bản ghi")
    public ResponseEntity<Object> searchAuditLogs(@RequestBody SearchRequest<AuditLogFilterRequest> request) {
        return ResponseBuilder.ok(auditLogQueryService.searchAuditLogs(request));
    }

    /**
     * Lấy chi tiết diff của một hành động theo id {@code table_log} (thông tin bảng + diff từng cột).
     */
    @GetMapping("/{id}/detail")
    @Operation(summary = "Xem chi tiết diff (giá trị cũ/mới từng cột)")
    public ResponseEntity<Object> getAuditDetail(@PathVariable("id") String id) {
        return ResponseBuilder.ok(auditLogQueryService.getAuditDetail(id));
    }
}
