package com.fis.inventory.controller;

import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.service.MinistryQualityCheckCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API tra cứu danh mục phục vụ màn kiểm tra chất lượng. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/ministry-quality-check-catalog")
@Tag(name = "MinistryQualityCheckCatalogController", description = "Tra cứu danh mục cho màn kiểm tra chất lượng")
public class MinistryQualityCheckCatalogController {

    private final MinistryQualityCheckCatalogService qualityCheckCatalogService;

    @GetMapping("/goods-categories")
    @Operation(summary = "Danh sách loại hàng theo bộ/ngành; bỏ ministryCode để lấy loại thuộc các Bộ/ngành DTQG")
    public ResponseEntity<Object> getGoodsCategories(
            @RequestParam(value = "ministryCode", required = false) String ministryCode) {
        return ResponseBuilder.ok(qualityCheckCatalogService.getGoodsCategories(ministryCode));
    }

    @GetMapping("/goods")
    @Operation(summary = "Danh sách hàng hóa theo loại hàng hoặc bộ/ngành; bỏ ministryCode để giới hạn vào các Bộ/ngành DTQG")
    public ResponseEntity<Object> getGoods(
            @RequestParam(value = "goodsCategoryId", required = false) Long goodsCategoryId,
            @RequestParam(value = "ministryCode", required = false) String ministryCode) {
        return ResponseBuilder.ok(qualityCheckCatalogService.getGoods(goodsCategoryId, ministryCode));
    }

    @GetMapping("/warehouses")
    @Operation(summary = "Danh sách phẳng kho con theo Bộ/ngành; bỏ ministryCode để lấy kho thuộc các Bộ/ngành DTQG")
    public ResponseEntity<Object> getWarehousesByMinistry(
            @RequestParam(value = "ministryCode", required = false) String ministryCode) {
        return ResponseBuilder.ok(qualityCheckCatalogService.getWarehousesByMinistry(ministryCode));
    }
}
