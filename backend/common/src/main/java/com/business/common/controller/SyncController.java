package com.business.common.controller;

import com.business.common.enums.SyncType;
import com.business.common.service.SyncService;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * API lấy dữ liệu đồng bộ từ hệ thống thứ ba theo {@link SyncType}.
 *
 * @author system
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/sync")
@ConditionalOnProperty(prefix = "sso.api", name = "enabled", havingValue = "true")
@Tag(name = "SyncController", description = "API lấy dữ liệu đồng bộ từ hệ thống thứ ba: Org, Position, User, Supplier, ...")
public class SyncController {

    private final SyncService syncService;

    @GetMapping("/all")
    @Operation(summary = "Lấy toàn bộ dữ liệu đồng bộ theo type")
    public ResponseEntity<Object> getAll(
            @Parameter(description = "Loại dữ liệu đồng bộ (USER, ORG_UNIT, POSITION, ...)")
            @RequestParam SyncType type) {
        List<Object> data = syncService.getAll(type);
        return ResponseBuilder.ok(data);
    }

    @GetMapping("/{type}/{id}")
    @Operation(summary = "Lấy dữ liệu đồng bộ theo type và id")
    public ResponseEntity<Object> getById(
            @Parameter(description = "Loại dữ liệu đồng bộ (USER, ORG_UNIT, POSITION, ...)")
            @PathVariable SyncType type,
            @Parameter(description = "Id bản ghi")
            @PathVariable Long id) {
        Object data = syncService.getById(type, id);
        return ResponseBuilder.ok(data);
    }
}
