package com.fis.integration.controller;

import com.fis.core.http.ResponseBuilder;
import com.fis.integration.model.IntegrationRequest;
import com.fis.integration.model.request.EndpointDto;
import com.fis.integration.service.EndpointConfigService;
import com.fis.integration.service.IntegrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Quản trị cấu hình endpoint bên thứ 3 (CRUD + ánh xạ giá trị) và gọi thử theo mã.
 *
 * @author system
 * @since 2026-07-16
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/integration")
@Tag(name = "IntegrationEndpointController", description = "Cấu hình động API bên thứ 3")
public class IntegrationEndpointController {

    private final EndpointConfigService endpointConfigService;
    private final IntegrationService integrationService;

    // region CRUD endpoint

    @PostMapping("/endpoints")
    @Operation(summary = "Tạo cấu hình endpoint")
    public ResponseEntity<Object> create(@RequestBody EndpointDto dto) {
        return ResponseBuilder.ok(endpointConfigService.create(dto));
    }

    @PutMapping("/endpoints")
    @Operation(summary = "Cập nhật cấu hình endpoint")
    public ResponseEntity<Object> update(@RequestBody EndpointDto dto) {
        return ResponseBuilder.ok(endpointConfigService.update(dto));
    }

    @DeleteMapping("/endpoints/{id}")
    @Operation(summary = "Ngừng hoạt động endpoint")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        endpointConfigService.delete(id);
        return ResponseBuilder.ok("Đã ngừng hoạt động");
    }

    @GetMapping("/endpoints/{id}")
    @Operation(summary = "Chi tiết endpoint")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(endpointConfigService.getById(id));
    }

    @GetMapping("/endpoints")
    @Operation(summary = "Danh sách endpoint")
    public ResponseEntity<Object> list(@RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "10") int size) {
        return ResponseBuilder.ok(endpointConfigService.list(page, size));
    }

    @PostMapping("/endpoints/{code}/reload-cache")
    @Operation(summary = "Xóa cache cấu hình một endpoint")
    public ResponseEntity<Object> reloadCache(@PathVariable String code) {
        endpointConfigService.evictCache(code);
        return ResponseBuilder.ok("Đã xóa cache");
    }

    // endregion

    // region Gọi

    @PostMapping("/{code}/call")
    @Operation(summary = "Gọi endpoint theo mã với dữ liệu đầu vào")
    public ResponseEntity<Object> call(@PathVariable String code,
                                       @RequestBody(required = false) Map<String, Object> input,
                                       @RequestHeader(value = "X-Idempotency-Key", required = false) String idempotencyKey) {
        IntegrationRequest request = IntegrationRequest.builder()
                .input(input)
                .idempotencyKey(idempotencyKey)
                .build();
        return ResponseBuilder.ok(integrationService.execute(code, request));
    }

    // endregion
}
