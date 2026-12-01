package com.fis.category.controller;

import com.fis.category.dto.EndpointConfigDto;
import com.fis.category.model.request.EndpointConfigFilterRequest;
import com.fis.category.service.EndpointConfigCatalogService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
 * Danh mục Điểm kết nối (ITG_ENDPOINT).
 *
 * <p>Đường dẫn riêng {@code /endpoint-config}; {@code /integration/endpoints} của thư viện
 * fis-integration giữ nguyên cho import-service, không đụng vào.
 *
 * @author system
 * @since 2026-09-23
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/endpoint-config")
@Tag(name = "EndpointConfigController", description = "Quản lý danh mục Điểm kết nối")
public class EndpointConfigController {

    private final EndpointConfigCatalogService endpointConfigCatalogService;
    private final MessageHelper messageHelper;

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(endpointConfigCatalogService.getById(id));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm (phân trang)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<EndpointConfigFilterRequest> request) {
        return ResponseBuilder.ok(endpointConfigCatalogService.search(request));
    }

    @PostMapping("/create")
    @Operation(summary = "Khai mới điểm kết nối")
    public ResponseEntity<Object> create(@RequestBody EndpointConfigDto dto) {
        EndpointConfigDto saved = endpointConfigCatalogService.create(dto);
        return ResponseBuilder.ok(saved, messageHelper.getMessage("endpointConfig.save.success", saved.getCode()));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật điểm kết nối")
    public ResponseEntity<Object> update(@RequestBody EndpointConfigDto dto) {
        EndpointConfigDto saved = endpointConfigCatalogService.update(dto);
        return ResponseBuilder.ok(saved, messageHelper.getMessage("endpointConfig.save.success", saved.getCode()));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa mềm điểm kết nối (chuyển Hết hiệu lực); đang được trỏ tới thì chặn")
    public ResponseEntity<Object> deactivate(@PathVariable Long id) {
        String code = endpointConfigCatalogService.deactivate(id);
        return ResponseBuilder.okMessage(messageHelper.getMessage("endpointConfig.delete.success", code));
    }

    @GetMapping("/{id}/used-by")
    @Operation(summary = "Những chỗ đang trỏ vào điểm kết nối này")
    public ResponseEntity<Object> usedBy(@PathVariable Long id) {
        return ResponseBuilder.ok(endpointConfigCatalogService.getUsedBy(id));
    }

    @GetMapping("/summary")
    @Operation(summary = "Dòng tổng cuối bảng: tổng số điểm, bao nhiêu nội bộ, bao nhiêu bên thứ 3")
    public ResponseEntity<Object> summary() {
        return ResponseBuilder.ok(endpointConfigCatalogService.getSummary());
    }

    @GetMapping("/active")
    @Operation(summary = "Danh sách điểm đang hoạt động (nguồn dropdown), lọc theo loại nếu truyền")
    public ResponseEntity<Object> getActive(@RequestParam(required = false) String endpointType) {
        return ResponseBuilder.ok(endpointConfigCatalogService.getActive(endpointType));
    }
}
