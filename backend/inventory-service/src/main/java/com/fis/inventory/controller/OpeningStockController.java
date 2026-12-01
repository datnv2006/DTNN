package com.fis.inventory.controller;

import com.fis.inventory.dto.OpeningStockDto;
import com.fis.inventory.model.request.OpeningStockFilterRequest;
import com.fis.inventory.service.OpeningStockService;
import com.fis.inventory.service.impl.OpeningStockExcelHelper;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * API màn "Tồn kho ban đầu của Bộ/Ngành" (menu Bộ, Ngành → Tồn kho ban đầu của Bộ/Ngành).
 *
 * <p>Nguồn combobox (Bộ/Ngành, Danh mục hàng DTQG, Tên hàng, cây Kho dự trữ) lấy từ API danh mục của
 * {@code category-service}; File đính kèm gắn qua {@code DocumentController} với OBJECT_TYPE {@code OPENING_STOCK}.</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/opening-stock")
@Tag(name = "OpeningStockController", description = "Tồn kho ban đầu của Bộ/Ngành")
public class OpeningStockController {

    private static final String EXPORT_FILE_NAME = "danh-sach-ton-kho-ban-dau-bo-nganh.xlsx";

    private final OpeningStockService openingStockService;

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm tồn kho ban đầu Bộ/Ngành có phân trang")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<OpeningStockFilterRequest> request) {
        return ResponseBuilder.ok(openingStockService.search(request));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách tồn kho ban đầu Bộ/Ngành ra Excel (theo điều kiện lọc, không phân trang)")
    public ResponseEntity<byte[]> export(@RequestBody SearchRequest<OpeningStockFilterRequest> request) {
        return excelResponse(openingStockService.exportList(request), EXPORT_FILE_NAME);
    }

    @GetMapping("/import-template")
    @Operation(summary = "Tải file mẫu bn-ton-kho_mau.xlsx (sheet Mau + 4 sheet tham chiếu)")
    public ResponseEntity<byte[]> importTemplate() {
        return excelResponse(openingStockService.importTemplate(), OpeningStockExcelHelper.TEMPLATE_FILE_NAME);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập tồn kho ban đầu Bộ/Ngành từ file .xlsx/.xls — khớp theo Mã, dòng lỗi bỏ qua",
            description = "Có dòng lỗi thì response kèm resultFileName + resultFileBase64 (file gốc + cột 'Ghi chú lỗi') "
                    + "để FE tự tải về.")
    public ResponseEntity<Object> importFile(@RequestPart("file") MultipartFile file) {
        return ResponseBuilder.ok(openingStockService.importFile(file));
    }

    @GetMapping("/params")
    @Operation(summary = "Tham số N (khoảng Thời điểm chốt) và M (hạn khóa Sửa/Xóa) đang áp dụng")
    public ResponseEntity<Object> getParams() {
        return ResponseBuilder.ok(openingStockService.getParams());
    }

    @GetMapping("/ministries")
    @Operation(summary = "Mọi Bộ/Ngành kèm cây kho của từng Bộ (combobox Bộ/Ngành, ô chọn Kho dự trữ)",
            description = "Đọc bỏ qua phân quyền dữ liệu kho — danh sách lựa chọn phải đủ các Bộ có bản ghi tồn kho.")
    public ResponseEntity<Object> getMinistries() {
        return ResponseBuilder.ok(openingStockService.getMinistries());
    }

    @GetMapping("/goods-categories")
    @Operation(summary = "Danh mục hàng DTQG của một Bộ/Ngành (bỏ trống ministryId ⇒ mọi danh mục có Bộ quản lý)")
    public ResponseEntity<Object> getGoodsCategories(
            @RequestParam(value = "ministryId", required = false) Long ministryId,
            @RequestParam(value = "includeUsed", required = false, defaultValue = "false") boolean includeUsed) {
        return ResponseBuilder.ok(openingStockService.getGoodsCategories(ministryId, includeUsed));
    }

    @GetMapping("/goods")
    @Operation(summary = "Tên hàng (mọi cấp, đang hoạt động) theo Bộ/Ngành và Danh mục hàng DTQG",
            description = "Có goodsCategoryId ⇒ hàng của danh mục đó; bỏ trống ⇒ hàng của mọi danh mục thuộc Bộ (ministryId).")
    public ResponseEntity<Object> getGoods(
            @RequestParam(value = "ministryId", required = false) Long ministryId,
            @RequestParam(value = "goodsCategoryId", required = false) Long goodsCategoryId,
            @RequestParam(value = "includeUsed", required = false, defaultValue = "false") boolean includeUsed) {
        return ResponseBuilder.ok(openingStockService.getGoods(ministryId, goodsCategoryId, includeUsed));
    }

    @GetMapping("/warehouses")
    @Operation(summary = "Kho dự trữ của một Bộ/Ngành, ánh xạ theo Danh mục hàng và Tên hàng",
            description = "Không chọn danh mục/hàng ⇒ mọi nút trong cây kho của Bộ; có chọn ⇒ chỉ kho đã có tồn kho của hàng/danh mục đó.")
    public ResponseEntity<Object> getWarehouses(
            @RequestParam(value = "ministryId", required = false) Long ministryId,
            @RequestParam(value = "goodsCategoryId", required = false) Long goodsCategoryId,
            @RequestParam(value = "goodsId", required = false) Long goodsId) {
        return ResponseBuilder.ok(openingStockService.getWarehouses(ministryId, goodsCategoryId, goodsId));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết tồn kho ban đầu Bộ/Ngành")
    public ResponseEntity<Object> getById(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(openingStockService.getById(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới tồn kho ban đầu Bộ/Ngành")
    public ResponseEntity<Object> create(@RequestBody OpeningStockDto dto) {
        return ResponseBuilder.ok(openingStockService.create(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật tồn kho ban đầu Bộ/Ngành (chỉ khi chưa quá hạn M ngày)")
    public ResponseEntity<Object> update(@RequestBody OpeningStockDto dto) {
        return ResponseBuilder.ok(openingStockService.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa cứng tồn kho ban đầu Bộ/Ngành (chỉ khi chưa quá hạn M ngày)")
    public ResponseEntity<Object> delete(@PathVariable("id") Long id) {
        openingStockService.delete(id);
        return ResponseBuilder.ok();
    }

    /** Thiếu {@code Content-Disposition} thì trình duyệt lưu file với tên endpoint, không có đuôi .xlsx. */
    private static ResponseEntity<byte[]> excelResponse(byte[] content, String fileName) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(content);
    }
}
