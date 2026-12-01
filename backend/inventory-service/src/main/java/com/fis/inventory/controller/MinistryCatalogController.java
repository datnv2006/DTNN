package com.fis.inventory.controller;

import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.service.MinistryCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API danh mục dùng chung của các màn Nhập/Xuất hàng từ các Bộ/Ngành. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/ministry-catalog")
@Tag(name = "MinistryCatalogController", description = "Danh mục dùng chung màn Bộ/Ngành")
public class MinistryCatalogController {

    private final MinistryCatalogService catalogService;

    @GetMapping("/ministries")
    @Operation(summary = "Bộ/Ngành DTQG (trừ BTC)")
    public ResponseEntity<Object> getMinistries() {
        return ResponseBuilder.ok(catalogService.getMinistries());
    }

    @GetMapping("/methods")
    @Operation(summary = "Loại nhập (direction=IMPORT, NHAP_*) hoặc loại xuất (direction=EXPORT, XUAT_*)")
    public ResponseEntity<Object> getMethods(@RequestParam("direction") String direction) {
        return ResponseBuilder.ok(catalogService.getMethods(direction));
    }

    @GetMapping("/categories")
    @Operation(summary = "Danh mục hàng theo Bộ")
    public ResponseEntity<Object> getCategories(@RequestParam("ministryCode") String ministryCode) {
        return ResponseBuilder.ok(catalogService.getCategories(ministryCode));
    }

    @GetMapping("/goods")
    @Operation(summary = "Tên hàng theo Danh mục hàng, kèm ĐVT")
    public ResponseEntity<Object> getGoods(@RequestParam("categoryId") Long categoryId) {
        return ResponseBuilder.ok(catalogService.getGoods(categoryId));
    }

    @GetMapping("/warehouses")
    @Operation(summary = "Cây kho dưới nút gốc Bộ")
    public ResponseEntity<Object> getWarehouses(@RequestParam("ministryCode") String ministryCode) {
        return ResponseBuilder.ok(catalogService.getWarehouses(ministryCode));
    }

    @GetMapping("/params")
    @Operation(summary = "Tham số N (validDays) / M (lockDays), mặc định 7")
    public ResponseEntity<Object> getParams() {
        return ResponseBuilder.ok(catalogService.getParams());
    }
}
