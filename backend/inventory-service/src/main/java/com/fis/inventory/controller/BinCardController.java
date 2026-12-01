package com.fis.inventory.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.dto.BinCardDto;
import com.fis.inventory.model.request.BinCardFilterRequest;
import com.fis.inventory.model.request.DocReasonRequest;
import com.fis.inventory.model.request.DocSubmitRequestDto;
import com.fis.inventory.model.request.PinRequest;
import com.fis.inventory.service.BinCardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/**
 * API Thẻ kho (STOCK_CARD, CARD_TYPE = STOCK_CARD) — menu Lưu kho › Thẻ kho, mẫu S21-H.
 *
 * <p>Tách khỏi {@code /stock-card} (Thẻ kiểm kê, CARD_TYPE = COUNT_CARD) dù chung bảng: 2 màn khác form,
 * khác nguồn dòng chi tiết. FE nạp ô Số phiếu qua {@code /vouchers}. Luồng duyệt được triển khai qua {@code StockCardWorkflowSupport}.</p>
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/bin-card")
@Tag(name = "BinCardController", description = "Quản lý thẻ kho")
public class BinCardController {

    private final BinCardService binCardService;

    @PutMapping("/update")
    @Operation(summary = "Cập nhật thẻ kho (chỉ Dự thảo)")
    public ResponseEntity<Object> updateBinCard(@RequestBody BinCardDto dto) {
        return ResponseBuilder.ok(binCardService.updateBinCard(dto));
    }

    @PostMapping("/summarize")
    @Operation(summary = "Tổng hợp thẻ — sinh thẻ Dự thảo cho Phiếu nhập kho Đã duyệt chưa có thẻ còn hiệu lực")
    public ResponseEntity<Object> summarize(
            @RequestParam(value = "goodsCategoryId", required = false) Long goodsCategoryId) {
        return ResponseBuilder.ok(binCardService.summarize(goodsCategoryId));
    }

    @GetMapping("/print-info")
    @Operation(summary = "Mã QHNS + Thủ kho của Ngăn/Lô — nguồn bản in S21-H khi thẻ chưa lưu")
    public ResponseEntity<Object> getPrintInfo(@RequestParam(value = "warehouseId", required = false) Long warehouseId) {
        return ResponseBuilder.ok(binCardService.getPrintInfo(warehouseId));
    }

    @GetMapping("/book-prices")
    @Operation(summary = "In sổ — các đơn giá có trên thẻ của Ngăn/Lô")
    public ResponseEntity<Object> getBookPrices(
            @RequestParam(value = "warehouseId", required = false) Long warehouseId,
            @RequestParam(value = "goodsCategoryId", required = false) Long goodsCategoryId) {
        return ResponseBuilder.ok(binCardService.getBookPrices(warehouseId, goodsCategoryId));
    }

    @GetMapping("/book")
    @Operation(summary = "In sổ — sổ kho S21-H của Ngăn/Lô × đơn giá trong khoảng ngày")
    public ResponseEntity<Object> getBook(
            @RequestParam(value = "warehouseId", required = false) Long warehouseId,
            @RequestParam(value = "unitPrice", required = false) BigDecimal unitPrice,
            @RequestParam(value = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "goodsCategoryId", required = false) Long goodsCategoryId) {
        return ResponseBuilder.ok(binCardService.getBook(warehouseId, unitPrice, fromDate, toDate, goodsCategoryId));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết thẻ kho")
    public ResponseEntity<Object> getBinCardById(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(binCardService.getBinCardById(id));
    }

    @PutMapping("/{id}/submit")
    @Operation(summary = "Gửi duyệt thẻ kho")
    public ResponseEntity<Object> submitBinCard(@PathVariable("id") Long id,
                                                 @RequestBody(required = false) DocSubmitRequestDto request) {
        BinCardDto submitted = binCardService.submitBinCard(id, request);
        // Chốt văn bản S21-H lúc gửi duyệt. Ngoài transaction gửi duyệt: sinh/lưu lỗi không được làm hỏng
        // việc gửi duyệt đã xong — Xem văn bản vẫn sinh trực tiếp được khi chưa có bản lưu.
        try {
            binCardService.renderAndStoreDocument(id);
        } catch (Exception e) {
            log.error("Không lưu được văn bản thẻ kho lúc gửi duyệt: id={}", id, e);
        }
        return ResponseBuilder.ok(submitted);
    }

    /** Xem văn bản mẫu S21-H: bản đã lưu lúc gửi duyệt nếu có, không thì sinh từ dữ liệu hiện tại. */
    @GetMapping("/{id}/render")
    @Operation(summary = "Xem văn bản thẻ kho — mẫu S21-H (PDF)",
            description = "attachment=false (mặc định) trả inline để FE nhúng xem; true ép tải xuống.")
    public ResponseEntity<byte[]> renderBinCard(@PathVariable("id") Long id,
                                                @RequestParam(value = "attachment", defaultValue = "false") boolean attachment) {
        BinCardService.RenderedFile file = binCardService.viewDocument(id);
        ContentDisposition disposition = (attachment ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(file.content());
    }

    @PutMapping("/{id}/approve")
    @Operation(summary = "Phê duyệt thẻ kho (mã PIN ký số)")
    public ResponseEntity<Object> approveBinCard(@PathVariable("id") Long id,
                                                  @RequestBody(required = false) PinRequest request) {
        return ResponseBuilder.ok(binCardService.approveBinCard(id, request == null ? null : request.getPin()));
    }

    @PutMapping("/{id}/reject")
    @Operation(summary = "Từ chối thẻ kho")
    public ResponseEntity<Object> rejectBinCard(@PathVariable("id") Long id,
                                                 @RequestBody(required = false) DocReasonRequest request) {
        return ResponseBuilder.ok(binCardService.rejectBinCard(id, request == null ? null : request.getReason()));
    }

    @PutMapping("/{id}/cancel")
    @Operation(summary = "Hủy văn bản thẻ kho")
    public ResponseEntity<Object> cancelBinCard(@PathVariable("id") Long id,
                                                 @RequestBody(required = false) DocReasonRequest request) {
        return ResponseBuilder.ok(binCardService.cancelBinCard(id, request == null ? null : request.getReason()));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm thẻ kho")
    public ResponseEntity<Object> searchBinCards(@RequestBody SearchRequest<BinCardFilterRequest> request) {
        return ResponseBuilder.ok(binCardService.searchBinCards(request));
    }

    /** Xuất Excel — gắn {@code Content-Disposition} để file tải về đúng tên, đúng đuôi .xlsx. */
    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách thẻ kho ra Excel (theo điều kiện lọc; có pagination thì chỉ xuất trang đó)")
    public ResponseEntity<byte[]> exportBinCards(@RequestBody SearchRequest<BinCardFilterRequest> request) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"the_kho.xlsx\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(binCardService.exportBinCards(request));
    }
}
