package com.fis.inventory.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.dto.StockCardDto;
import com.fis.inventory.model.request.DocReasonRequest;
import com.fis.inventory.model.request.DocSubmitRequestDto;
import com.fis.inventory.model.request.PinRequest;
import com.fis.inventory.model.request.StockCardFilterRequest;
import com.fis.inventory.service.StockCardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * API Thẻ kiểm kê (STOCK_CARD, CARD_TYPE = COUNT_CARD) — menu Lưu kho › Thẻ kiểm kê.
 *
 * <p>Lưới "Bảng chi tiết" (STOCK_LEDGER): BE tự lấy hàng tồn khi create/update, client chỉ gửi Số lượng
 * tồn thực tế; FE nạp ô Đơn giá qua {@code /lot-prices}, xem trước bảng qua {@code /lot-stock}. Luồng
 * duyệt được triển khai qua {@code StockCardWorkflowSupport}.</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/stock-card")
@Tag(name = "StockCardController", description = "Quản lý thẻ kiểm kê")
public class StockCardController {

    private final StockCardService stockCardService;

    @PostMapping("/create")
    @Operation(summary = "Thêm mới thẻ kiểm kê")
    public ResponseEntity<Object> createStockCard(@RequestBody StockCardDto dto) {
        return ResponseBuilder.ok(stockCardService.createStockCard(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật thẻ kiểm kê (chỉ Dự thảo)")
    public ResponseEntity<Object> updateStockCard(@RequestBody StockCardDto dto) {
        return ResponseBuilder.ok(stockCardService.updateStockCard(dto));
    }

    /** Khai TRƯỚC {@code /{id}} cho dễ đọc; Spring vẫn ưu tiên path literal hơn path variable. */
    @GetMapping("/lot-prices")
    @Operation(summary = "Các đơn giá đang có tồn tại Ngăn/Lô theo Loại hàng — nguồn ô Đơn giá")
    public ResponseEntity<Object> getLotPrices(
            @RequestParam(value = "warehouseId", required = false) Long warehouseId,
            @RequestParam(value = "goodsCategoryId", required = false) Long goodsCategoryId) {
        return ResponseBuilder.ok(stockCardService.getLotPrices(warehouseId, goodsCategoryId));
    }

    /**
     * {@code unitPrices} = các đơn giá đã chọn (lặp tham số hoặc phân cách dấu phẩy); {@code cutoffTime} = Thời điểm
     * kiểm kê (ngày + giờ) — so với thời điểm DUYỆT của phiếu.
     */
    @GetMapping("/lot-stock")
    @Operation(summary = "Hàng tồn tại Ngăn/Lô theo Loại hàng + các Đơn giá — Bảng chi tiết của thẻ")
    public ResponseEntity<Object> getLotStock(
            @RequestParam(value = "warehouseId", required = false) Long warehouseId,
            @RequestParam(value = "goodsCategoryId", required = false) Long goodsCategoryId,
            @RequestParam(value = "unitPrices", required = false) List<BigDecimal> unitPrices,
            @RequestParam(value = "cutoffTime", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime cutoffTime) {
        return ResponseBuilder.ok(stockCardService.getLotStock(warehouseId, goodsCategoryId, unitPrices, cutoffTime));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết thẻ kiểm kê")
    public ResponseEntity<Object> getStockCardById(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(stockCardService.getStockCardById(id));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa thẻ kiểm kê (chỉ Dự thảo)")
    public ResponseEntity<Object> deleteStockCard(@PathVariable("id") Long id) {
        stockCardService.deleteStockCard(id);
        return ResponseBuilder.okMessage("Xóa thẻ kiểm kê thành công");
    }

    /** Cùng convention {@code ApDomainController.deleteMany}: DELETE + body mảng id. */
    @DeleteMapping("/delete-many")
    @Operation(summary = "Xóa hàng loạt thẻ kiểm kê (chỉ Dự thảo)")
    public ResponseEntity<Object> deleteStockCards(@RequestBody Long[] ids) {
        stockCardService.deleteStockCards(Arrays.asList(ids));
        return ResponseBuilder.okMessage("Xóa thẻ kiểm kê thành công");
    }

    @PutMapping("/{id}/submit")
    @Operation(summary = "Gửi duyệt thẻ kiểm kê")
    public ResponseEntity<Object> submitStockCard(@PathVariable("id") Long id,
                                                   @RequestBody(required = false) DocSubmitRequestDto request) {
        return ResponseBuilder.ok(stockCardService.submitStockCard(id, request));
    }

    @PutMapping("/{id}/approve")
    @Operation(summary = "Phê duyệt thẻ kiểm kê (mã PIN ký số)")
    public ResponseEntity<Object> approveStockCard(@PathVariable("id") Long id,
                                                    @RequestBody(required = false) PinRequest request) {
        return ResponseBuilder.ok(stockCardService.approveStockCard(id, request == null ? null : request.getPin()));
    }

    @PutMapping("/{id}/reject")
    @Operation(summary = "Từ chối thẻ kiểm kê")
    public ResponseEntity<Object> rejectStockCard(@PathVariable("id") Long id,
                                                   @RequestBody(required = false) DocReasonRequest request) {
        return ResponseBuilder.ok(stockCardService.rejectStockCard(id, request == null ? null : request.getReason()));
    }

    @PutMapping("/{id}/cancel")
    @Operation(summary = "Hủy văn bản thẻ kiểm kê")
    public ResponseEntity<Object> cancelStockCard(@PathVariable("id") Long id,
                                                   @RequestBody(required = false) DocReasonRequest request) {
        return ResponseBuilder.ok(stockCardService.cancelStockCard(id, request == null ? null : request.getReason()));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm thẻ kiểm kê")
    public ResponseEntity<Object> searchStockCards(@RequestBody SearchRequest<StockCardFilterRequest> request) {
        return ResponseBuilder.ok(stockCardService.searchStockCards(request));
    }

    /**
     * Xuất Excel. Phải gắn {@code Content-Disposition} kèm tên file, thiếu header này thì file tải về
     * mang tên endpoint ({@code export}) và không có đuôi .xlsx.
     */
    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách thẻ kiểm kê ra Excel (theo điều kiện lọc; có pagination thì chỉ xuất trang đó)")
    public ResponseEntity<byte[]> exportStockCards(@RequestBody SearchRequest<StockCardFilterRequest> request) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"the_kiem_ke.xlsx\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(stockCardService.exportStockCards(request));
    }
}
