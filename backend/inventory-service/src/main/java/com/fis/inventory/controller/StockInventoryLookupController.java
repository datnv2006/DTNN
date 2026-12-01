package com.fis.inventory.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.model.request.StockInventoryFilterRequest;
import com.fis.inventory.service.StockInventoryLookupService;
import com.fis.inventory.service.StockOrderGoodsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tra cứu hàng tồn kho (Tra cứu → Tra cứu hàng tồn kho) — chỉ đọc.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/stock-inventory-lookup")
@Tag(name = "StockInventoryLookup", description = "Tra cứu hàng tồn kho — chỉ đọc")
public class StockInventoryLookupController {

    private static final String EXPORT_FILE = "tra_cuu_theo_hien_trang.xlsx";

    private final StockInventoryLookupService service;
    private final StockOrderGoodsService orderGoodsService;

    @PostMapping("/search")
    @Operation(summary = "Danh sách tồn kho theo mặt hàng × nút kho (tìm nhanh, cây kho, cây hàng hóa)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<StockInventoryFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }

    @GetMapping("/{id}/serials")
    @Operation(summary = "Danh sách serial còn trong kho của một dòng tồn — page đếm từ 1")
    public ResponseEntity<Object> serials(@PathVariable Long id,
                                          @RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "10") int size) {
        return ResponseBuilder.ok(service.serials(id, page, size));
    }

    @GetMapping("/by-order")
    @Operation(summary = "Chi tiết hàng theo Lệnh nhập kho (app): vị trí, SL còn tồn, trạng thái, chất lượng, hạn bảo quản",
            description = "orderNo = số lệnh nhập kho. Lần nhập thuộc lệnh khi phiếu nhập kho gắn lệnh (ô Số lệnh nhập kho); "
                    + "phiếu cũ chưa gắn lệnh chỉ được tính khi QĐ của nó có đúng 1 lệnh (matchedBy=DECISION).")
    public ResponseEntity<Object> byOrder(@RequestParam("orderNo") String orderNo) {
        return ResponseBuilder.ok(orderGoodsService.byOrder(orderNo));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách theo điều kiện đang áp dụng")
    public ResponseEntity<byte[]> export(@RequestBody SearchRequest<StockInventoryFilterRequest> request) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + EXPORT_FILE + "\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(service.export(request));
    }
}
