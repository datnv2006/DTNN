package com.fis.inventory.controller;

import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.service.StockLotDecisionLookupService;
import com.fis.inventory.service.StockLotLookupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tra theo Lô kho — nguồn "Lấy dữ liệu ngoài" của form chứng từ động: hàng thực trong Lô (điểm kết nối
 * {@code API_LOT_GOODS_LOOKUP}) và Số quyết định nhập kho của Lô (điểm kết nối {@code API_LOT_IMPORT_DECISION_LOOKUP}).
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/stock-lot-lookup")
@Tag(name = "StockLotLookupController", description = "Tra theo Lô kho — chỉ đọc")
public class StockLotLookupController {

    private final StockLotLookupService service;
    private final StockLotDecisionLookupService decisionService;

    @GetMapping("/goods")
    @Operation(summary = "Mặt hàng thực trong Lô (Tên hàng + tồn) cho Phiếu kiểm tra chất lượng",
            description = "lotId = LOT_ID, nhiều lô cách nhau dấu phẩy. inspectionKind = Loại kiểm tra: trống hoặc 0 (Trước khi "
                    + "nhập kho) ⇒ trả rỗng. Trả {goodsId, goodsName, qty}; lô không có hàng ⇒ {}.")
    public ResponseEntity<Object> goods(@RequestParam(value = "lotId", required = false) String lotId,
                                        @RequestParam(value = "inspectionKind", required = false) String inspectionKind) {
        return ResponseBuilder.ok(service.lotGoods(lotId, inspectionKind));
    }

    @GetMapping("/import-decision")
    @Operation(summary = "Số quyết định nhập kho của Lô cho Biên bản lấy mẫu",
            description = "lotId = LOT_ID (một lô). Số quyết định ghi trên Biên bản nhập đầy kho mới nhất của Lô (không tính "
                    + "Từ chối / Đã hủy). Trả {decisionNo}; lô chưa có biên bản hoặc biên bản không ghi số quyết định ⇒ {}.")
    public ResponseEntity<Object> importDecision(@RequestParam(value = "lotId", required = false) String lotId) {
        return ResponseBuilder.ok(decisionService.importDecision(lotId));
    }
}
