package com.fis.category.controller;

import com.fis.category.dto.GoodsCategoryDto;
import com.fis.category.model.request.GoodsCategoryFilterRequest;
import com.fis.category.service.GoodsCategoryService;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.fis.category.model.response.FileDownloadDto;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * API Danh mục loại hàng hóa.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/goods-category")
@Tag(name = "GoodsCategoryController", description = "Quản lý danh mục loại hàng hóa")
public class GoodsCategoryController {

    private final GoodsCategoryService goodsCategoryService;
    private final MessageHelper messageHelper;

    @PostMapping("/create")
    @Operation(summary = "Thêm mới loại hàng hóa")
    public ResponseEntity<Object> createGoodsCategory(@Valid @RequestBody GoodsCategoryDto dto) {
        return ResponseBuilder.ok(goodsCategoryService.createGoodsCategory(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật loại hàng hóa")
    public ResponseEntity<Object> updateGoodsCategory(@Valid @RequestBody GoodsCategoryDto dto) {
        return ResponseBuilder.ok(goodsCategoryService.updateGoodsCategory(dto));
    }

    @GetMapping("/template")
    @Operation(summary = "Tải file mẫu Excel (.xlsx)")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] templateData = goodsCategoryService.downloadTemplate();

        HttpHeaders headers = new HttpHeaders();
        String filename = "dm-loai-hang-hoa_mau.xlsx";
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(templateData.length);

        return new ResponseEntity<>(templateData, headers, HttpStatus.OK);
    }

    @GetMapping("/{id:\\d+}")
    @Operation(summary = "Lấy chi tiết loại hàng hóa")
    public ResponseEntity<Object> getGoodsCategoryById(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(goodsCategoryService.getGoodsCategoryById(id));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa loại hàng hóa")
    public ResponseEntity<Object> deleteGoodsCategory(@PathVariable("id") Long id) {
        goodsCategoryService.deleteGoodsCategory(id);
        return ResponseBuilder.okMessage("Xóa loại hàng hóa thành công");
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm loại hàng hóa")
    public ResponseEntity<Object> searchGoodsCategory(@RequestBody SearchRequest<GoodsCategoryFilterRequest> request) {
        return ResponseBuilder.ok(goodsCategoryService.searchGoodsCategory(request));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập dữ liệu từ Excel (.xlsx)")
    public ResponseEntity<Object> importExcel(@RequestParam("file") MultipartFile file) {
        return ResponseBuilder.ok(goodsCategoryService.importExcel(file), messageHelper.getMessage("goodsCategory.import.success"));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất dữ liệu ra Excel")
    public ResponseEntity<byte[]> exportExcel(@RequestBody SearchRequest<GoodsCategoryFilterRequest> request) {
        PageableResponse<GoodsCategoryDto> allData = goodsCategoryService.searchGoodsCategory(request);
        byte[] excelData = goodsCategoryService.exportToExcel(allData.getContent());

        HttpHeaders headers = new HttpHeaders();
        String today = LocalDate.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        String filename = "loai-hang-hoa-" + today + ".xlsx";

        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(excelData.length);

        return new ResponseEntity<>(excelData, headers, HttpStatus.OK);
    }

    @GetMapping("/active-classes")
    @Operation(summary = "Lấy danh sách tên loại hàng hóa đang hoạt động (distinct) cho combobox màn khác")
    public ResponseEntity<Object> getActiveGoodsClassNames() {
        return ResponseBuilder.ok(goodsCategoryService.getActiveGoodsClassNames());
    }

    @GetMapping("/active-names")
    @Operation(summary = "Lấy danh sách tên loại hàng hóa đang hoạt động (distinct) cho combobox màn khác")
    public ResponseEntity<Object> getActiveCategoryNames() {
        return ResponseBuilder.ok(goodsCategoryService.getActiveCategoryNames());
    }

    @GetMapping("/file/download")
    @Operation(summary = "Tải tệp đính kèm loại hàng hóa")
    public ResponseEntity<byte[]> downloadAttachment(
            @RequestParam(name = "fileId", required = false) Long fileId,
            @RequestParam(name = "path", required = false) String path,
            @RequestParam(name = "filename", required = false) String filename) {
        FileDownloadDto dto = goodsCategoryService.downloadAttachment(fileId, path, filename);
        String encodedFileName = URLEncoder.encode(dto.getFileName(), StandardCharsets.UTF_8).replace("+", "%20");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedFileName);
        return ResponseEntity.ok()
                .headers(headers)
                .body(dto.getContent());
    }
}