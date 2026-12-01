package com.fis.category.controller;

import com.fis.category.model.request.KeycloakUserFilterRequest;
import com.fis.category.model.request.KeycloakUserRequest;
import com.fis.category.service.KeycloakUserService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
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

@RestController
@RequiredArgsConstructor
@RequestMapping("/users")
@Tag(name = "KeycloakUserController", description = "Quản lý tài khoản người dùng trên Keycloak")
public class KeycloakUserController {

    private final KeycloakUserService keycloakUserService;

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm người dùng trên Keycloak")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<KeycloakUserFilterRequest> request) {
        return ResponseBuilder.ok(keycloakUserService.search(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy thông tin người dùng trên Keycloak")
    public ResponseEntity<Object> getById(@PathVariable String id) {
        return ResponseBuilder.ok(keycloakUserService.getById(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Tạo tài khoản Keycloak")
    public ResponseEntity<Object> create(@RequestBody KeycloakUserRequest request) {
        return ResponseBuilder.ok(keycloakUserService.create(request));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật tài khoản Keycloak")
    public ResponseEntity<Object> update(@RequestBody KeycloakUserRequest request) {
        return ResponseBuilder.ok(keycloakUserService.update(request));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa tài khoản Keycloak")
    public ResponseEntity<Object> delete(@PathVariable String id) {
        keycloakUserService.delete(id);
        return ResponseBuilder.ok();
    }

    @GetMapping("/sync_position")
    @Operation(summary = "Lấy vị trí")
    public ResponseEntity<Object> getSyncPosition() {
        return ResponseBuilder.ok(keycloakUserService.getPositions());
    }

    @GetMapping("/sync_org_unit")
    @Operation(summary = "Lấy đơn vị")
    public ResponseEntity<Object> getOrgUnit() {
        return ResponseBuilder.ok(keycloakUserService.getOrgUnits());
    }
}
