package com.fis.category.controller;

import com.fis.category.dto.GoodsComponentDto;
import com.fis.category.dto.GoodsComponentImportResultDto;
import com.fis.category.model.request.GoodsComponentFilterRequest;
import com.fis.category.service.GoodsComponentService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * API Danh sách bộ phận / phụ kiện của hàng hóa vật tư. Tham số {@code type} = ACCESSORY (Phụ kiện) | PART (Bộ phận).
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/goods-component")
@Tag(name = "GoodsComponentController", description = "Quản lý danh sách bộ phận/phụ kiện hàng hóa vật tư")
public class GoodsComponentController {

    private final GoodsComponentService goodsComponentService;
    private final MessageHelper messageHelper;

    @GetMapping("/tree")
    @Operation(summary = "Cây hàng hóa vật tư (loại hàng nhóm VT) kèm số đếm của tab")
    public ResponseEntity<Object> getTree(@RequestParam("type") String type) {
        return ResponseBuilder.ok(goodsComponentService.getTree(type));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm (phân trang) — filter.componentType bắt buộc")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<GoodsComponentFilterRequest> request) {
        return ResponseBuilder.ok(goodsComponentService.search(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(goodsComponentService.getById(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới (tự gán Hiệu lực)")
    public ResponseEntity<Object> create(@RequestBody GoodsComponentDto dto) {
        return ResponseBuilder.ok(goodsComponentService.create(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật (chỉ sửa Tên; Mã/loại/hàng hóa bị khóa)")
    public ResponseEntity<Object> update(@RequestBody GoodsComponentDto dto) {
        return ResponseBuilder.ok(goodsComponentService.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa mềm — chuyển Hết hiệu lực")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        goodsComponentService.delete(id);
        return ResponseBuilder.ok(messageHelper.getMessage("goodsComponent.delete.success"));
    }

    @GetMapping("/import/template")
    @Operation(summary = "Tải file Excel mẫu (Mau-nhap-phu-kien.xlsx / Mau-nhap-bo-phan.xlsx)")
    public ResponseEntity<byte[]> downloadTemplate(@RequestParam("type") String type) {
        byte[] data = goodsComponentService.downloadImportTemplate(type);
        String filename = "PART".equalsIgnoreCase(type.trim()) ? "Mau-nhap-bo-phan.xlsx" : "Mau-nhap-phu-kien.xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(data.length)
                .body(data);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập từ file Excel — all-or-nothing, lỗi trả 400 kèm danh sách lỗi")
    public ResponseEntity<Object> importExcel(@RequestParam("type") String type,
                                              @RequestPart("file") MultipartFile file) {
        GoodsComponentImportResultDto result = goodsComponentService.importExcel(type, file);
        if (result.getErrorRows() > 0) {
            return ResponseBuilder.create(result, HttpStatus.BAD_REQUEST,
                    messageHelper.getMessage("goodsComponent.import.failed"));
        }
        return ResponseBuilder.ok(result, messageHelper.getMessage("goodsComponent.import.success", result.getSuccessRows()));
    }
}
