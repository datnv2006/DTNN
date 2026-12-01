package com.fis.category.controller;

import com.fis.category.dto.WarehousePermissionDto.Add;
import com.fis.category.dto.WarehousePermissionDto.Update;
import com.fis.category.service.WarehousePermissionService;
import com.fis.core.http.ResponseBuilder;
import com.fis.security.util.SecurityUtils;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/warehouse-permission")
@Tag(name = "WarehousePermission", description = "Gán quyền người dùng trên cây kho và tính quyền kế thừa")
public class WarehousePermissionController {
    private final WarehousePermissionService service;

    @GetMapping("/tree")
    public ResponseEntity<Object> tree() { return ResponseBuilder.ok(service.tree()); }

    @GetMapping("/users")
    public ResponseEntity<Object> users(@RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseBuilder.ok(service.searchUsers(keyword, page, size));
    }

    @GetMapping("/node/{warehouseId}")
    public ResponseEntity<Object> panel(@PathVariable Long warehouseId) { return ResponseBuilder.ok(service.panel(warehouseId)); }

    @PostMapping("/node/{warehouseId}")
    public ResponseEntity<Object> add(@PathVariable Long warehouseId, @RequestBody Add request) {
        return ResponseBuilder.ok(service.add(warehouseId, request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Object> update(@PathVariable Long id, @RequestBody Update request) { return ResponseBuilder.ok(service.update(id, request)); }

    @DeleteMapping("/{id}")
    public ResponseEntity<Object> remove(@PathVariable Long id) { service.remove(id); return ResponseBuilder.ok(); }

    @GetMapping("/my/{warehouseId}")
    public ResponseEntity<Object> my(@PathVariable Long warehouseId) {
        return ResponseBuilder.ok(service.resolve(warehouseId, SecurityUtils.getSubject()));
    }
}
