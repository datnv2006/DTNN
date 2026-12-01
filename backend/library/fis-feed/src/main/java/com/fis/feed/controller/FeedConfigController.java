package com.fis.feed.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import com.fis.feed.dto.FeedConfigDto;
import com.fis.feed.dto.FeedConfigFilterRequest;
import com.fis.feed.service.FeedConfigApiService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API cấu hình feed sang Kho dữ liệu dùng chung. Khuôn {@code AuditConfigController}: controller mỏng, bật bằng cờ
 * {@code feed.api.enabled=true} (chỉ bật ở category-service; gateway {@code /category} + context-path {@code /api} ⇒
 * {@code /category/api/feed-config}); phân quyền do gateway/filter của service như các API quản trị khác.
 * Không có endpoint nào nhận SQL tự do.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/feed-config")
@ConditionalOnProperty(prefix = "feed.api", name = "enabled", havingValue = "true")
@Tag(name = "FeedConfigController", description = "Cấu hình đẩy dữ liệu sang Kho dữ liệu dùng chung (Kafka)")
public class FeedConfigController {

    private final FeedConfigApiService service;
    private final MessageHelper messageHelper;

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm cấu hình feed (phân trang)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<FeedConfigFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }

    @GetMapping("/meta")
    @Operation(summary = "Lan can của feed: bảng TABLE được phép, kết nối, tiền tố topic, tên cố định của bản tin")
    public ResponseEntity<Object> meta() {
        return ResponseBuilder.ok(service.meta());
    }

    @GetMapping("/source-fields")
    @Operation(summary = "Trường chọn được của một nguồn: vùng đầu + từng lưới")
    public ResponseEntity<Object> sourceFields(@RequestParam String kind, @RequestParam String ref) {
        return ResponseBuilder.ok(service.sourceFields(kind, ref));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết cấu hình kèm toàn bộ fields")
    public ResponseEntity<Object> get(@PathVariable Long id) {
        return ResponseBuilder.ok(service.get(id));
    }

    @PostMapping
    @Operation(summary = "Tạo cấu hình (kèm fields)")
    public ResponseEntity<Object> create(@RequestBody FeedConfigDto dto) {
        return ResponseBuilder.ok(service.create(dto));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Sửa cấu hình (thay cả bộ fields)")
    public ResponseEntity<Object> update(@PathVariable Long id, @RequestBody FeedConfigDto dto) {
        return ResponseBuilder.ok(service.update(id, dto));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xoá cấu hình và các fields")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseBuilder.ok(messageHelper.getMessage("feedConfig.delete.success"));
    }

    @PostMapping("/{id}/preview")
    @Operation(summary = "Ráp thử bản tin của một bản ghi, KHÔNG gửi")
    public ResponseEntity<Object> preview(@PathVariable Long id, @RequestParam String key) {
        return ResponseBuilder.ok(service.preview(id, key));
    }

    @PostMapping("/refresh-cache")
    @Operation(summary = "Xoá cache cấu hình feed của service này")
    public ResponseEntity<Object> refreshCache() {
        service.refreshCache();
        return ResponseBuilder.ok(messageHelper.getMessage("feedConfig.refreshCache.success"));
    }
}
