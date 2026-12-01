package com.fis.category.controller;

import com.fis.category.dto.GoodsImportResultDto;
import com.fis.category.model.request.GoodsFilterRequest;
import com.fis.category.model.request.GoodsWithAttrRequest;
import com.fis.category.service.GoodsService;
import com.fis.category.service.GoodsAttachmentService;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.common.model.request.SearchRequest;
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

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * API Danh mục hàng hóa.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/goods")
@Tag(name = "GoodsController", description = "Quản lý danh mục hàng hóa")
public class GoodsController {

    private final GoodsService goodsService;
    private final GoodsAttachmentService goodsAttachmentService;

    @PostMapping(value = "/create", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Thêm mới hàng hóa + thuộc tính + tệp đính kèm")
    public ResponseEntity<Object> createGoods(
            @RequestPart("data") GoodsWithAttrRequest request,
            @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return ResponseBuilder.ok(goodsService.createGoodsWithAttributes(request, files));
    }
    @PutMapping(value = "/update", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Cập nhật hàng hóa + thuộc tính + tệp đính kèm")
    public ResponseEntity<Object> updateGoods(
            @RequestPart("data") GoodsWithAttrRequest request,
            @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return ResponseBuilder.ok(goodsService.updateGoodsWithAttributes(request, files));
    }

    @GetMapping("/tree")
    @Operation(summary = "Lấy cây hàng hóa")
    public ResponseEntity<Object> getGoodsTree() {
        return ResponseBuilder.ok(goodsService.getTree());
    }

    @GetMapping("/detail/{id}")
    @Operation(summary = "Lấy chi tiết hàng hóa + thuộc tính")
    public ResponseEntity<Object> getGoodsById(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(goodsService.getGoodsWithAttributeById(id));
    }

    @GetMapping("/{id}/children")
    @Operation(summary = "Lấy danh sách hàng hóa con trực tiếp")
    public ResponseEntity<Object> getGoodsChildren(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(goodsService.getGoodsChildren(id));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa hàng hóa")
    public ResponseEntity<Object> deleteGoods(@PathVariable("id") Long id) {
        goodsService.inActiveGoods(id);
        return ResponseBuilder.okMessage("Xóa hàng hóa thành công");
    }

    @GetMapping("/attachments/{documentId}/download")
    @Operation(summary = "Tải file đính kèm hàng hóa")
    public ResponseEntity<byte[]> downloadAttachment(@PathVariable Long documentId) {
        var file = goodsAttachmentService.download(documentId);
        MediaType type;
        try {
            type = file.contentType() == null
                    ? MediaType.APPLICATION_OCTET_STREAM
                    : MediaType.parseMediaType(file.contentType());
        } catch (Exception ignored) {
            type = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.fileName() + "\"")
                .contentType(type)
                .contentLength(file.content().length)
                .body(file.content());
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm hàng hóa")
    public ResponseEntity<Object> searchGoods(@RequestBody SearchRequest<GoodsFilterRequest> request) {
        return ResponseBuilder.ok(goodsService.searchGoods(request));
    }

    @GetMapping("/active-names")
    @Operation(summary = "Lấy danh sách tên hàng hóa active")
    public ResponseEntity<Object> getActiveGoodsNames(
            @RequestParam(value = "goodsCategoryId", required = false) Long goodsCategoryId,
            @RequestParam(value = "goodsClassName", required = false) String goodsClassName) {
        return ResponseBuilder.ok(goodsService.getActiveGoodsNames(goodsCategoryId, goodsClassName));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập dữ liệu hàng hóa từ file Excel (.xlsx)")
    public ResponseEntity<Object> importExcel(@RequestPart("file") MultipartFile file) {
        GoodsImportResultDto result = goodsService.importExcel(file);
        if (result.getErrorRows() > 0) {
            return ResponseBuilder.create(
                    result,
                    HttpStatus.BAD_REQUEST,
                    "Nhập danh sách hàng hóa thất bại"
            );
        }
        return ResponseBuilder.ok(result, "Nhập danh sách hàng hóa thành công");
    }
    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách hàng hóa ra file Excel (.xlsx)")
    public ResponseEntity<byte[]> exportExcel() {
        byte[] excelData = goodsService.exportToExcel();
        HttpHeaders headers = new HttpHeaders();
        String today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH)
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        String filename = "goods-list-" + today + ".xlsx";
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(excelData.length);
        return new ResponseEntity<>(excelData, headers, HttpStatus.OK);
    }

    @GetMapping("/template")
    @Operation(summary = "Tải file mẫu Excel (.xlsx)")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] templateData = goodsService.downloadTemplate();

        HttpHeaders headers = new HttpHeaders();
        String filename = "dm-loai-hang-hoa-dtqg_mau.xlsx";
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(templateData.length);

        return new ResponseEntity<>(templateData, headers, HttpStatus.OK);
    }

}
