package com.fis.category.controller;

import com.fis.category.dto.GoodsAttributeDto;
import com.fis.category.dto.GoodsAttributeImportResultDto;
import com.fis.category.model.request.GoodsAttributeFilterRequest;
import com.fis.category.model.response.FileDownloadDto;
import com.fis.category.service.GoodsAttributeService;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Controller quản lý danh mục Thuộc tính hàng hóa - VTTB (GOODS_ATTRIBUTE + GOODS_ATTRIBUTE_VALUE).
 *
 * @author system
 * @since 2026-09-03
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/goods-attribute")
@Tag(name = "GoodsAttributeController", description = "Quản lý danh mục Thuộc tính hàng hóa - VTTB")
public class GoodsAttributeController {

    private final GoodsAttributeService goodsAttributeService;
    private final MessageHelper messageHelper;

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết thuộc tính hàng hóa theo ID")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(goodsAttributeService.getGoodsAttributeById(id));
    }

    @GetMapping("/goods-categories")
    @Operation(summary = "Lấy danh sách loại hàng hóa áp dụng từ bảng GOODS_CATEGORY (status = 1)")
    public ResponseEntity<Object> getGoodsCategories() {
        return ResponseBuilder.ok(goodsAttributeService.getGoodsCategories());
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm thuộc tính hàng hóa (phân trang & lọc)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<GoodsAttributeFilterRequest> request) {
        return ResponseBuilder.ok(goodsAttributeService.searchGoodsAttributes(request));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới thuộc tính hàng hóa")
    public ResponseEntity<Object> create(@RequestBody GoodsAttributeDto dto) {
        return ResponseBuilder.ok(goodsAttributeService.addNewGoodsAttribute(dto),
                messageHelper.getMessage("goodsAttribute.create.success"));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật thuộc tính hàng hóa")
    public ResponseEntity<Object> update(@RequestBody GoodsAttributeDto dto) {
        return ResponseBuilder.ok(goodsAttributeService.updateGoodsAttribute(dto),
                messageHelper.getMessage("goodsAttribute.update.success"));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa mềm thuộc tính hàng hóa (chuyển trạng thái 0)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        goodsAttributeService.deleteGoodsAttribute(id);
        return ResponseBuilder.okMessage(messageHelper.getMessage("goodsAttribute.delete.success"));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập dữ liệu từ file Excel (.xlsx) — trả về trực tiếp file log và tự động tải về")
    public ResponseEntity<byte[]> importExcel(@RequestParam("file") MultipartFile file) {
        GoodsAttributeImportResultDto result = goodsAttributeService.importExcel(file);
        byte[] logFileBytes = Base64.getDecoder().decode(result.getFileContent());

        String msg;
        if (result.getErrorCount() == 0) {
            msg = messageHelper.getMessage("goodsAttribute.import.success");
        } else if (result.getSuccessCount() > 0) {
            msg = messageHelper.getMessage("goodsAttribute.import.partialSuccess", result.getSuccessCount(), result.getErrorCount());
        } else {
            msg = messageHelper.getMessage("goodsAttribute.import.allFailed", result.getErrorCount());
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(logFileBytes.length);
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + result.getFileName());
        headers.set("X-Total-Rows", String.valueOf(result.getTotalRows()));
        headers.set("X-Success-Count", String.valueOf(result.getSuccessCount()));
        headers.set("X-Error-Count", String.valueOf(result.getErrorCount()));
        headers.set("X-Status-Message", URLEncoder.encode(msg, StandardCharsets.UTF_8).replace("+", "%20"));

        if (result.getErrorDetails() != null && !result.getErrorDetails().isEmpty()) {
            List<String> details = result.getErrorDetails();
            List<String> headerDetails = new ArrayList<>();
            int totalLen = 0;
            for (String err : details) {
                if (headerDetails.size() >= 30 || (totalLen + err.length() > 2500)) {
                    int remaining = details.size() - headerDetails.size();
                    if (remaining > 0) {
                        headerDetails.add(messageHelper.getMessage("goodsAttribute.import.andMoreErrors", remaining));
                    }
                    break;
                }
                headerDetails.add(err);
                totalLen += err.length();
            }
            headers.set("X-Error-Details", URLEncoder.encode(String.join("|||", headerDetails), StandardCharsets.UTF_8).replace("+", "%20"));
        }

        headers.set(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                "Content-Disposition, X-Total-Rows, X-Success-Count, X-Error-Count, X-Status-Message, X-Error-Details");

        return new ResponseEntity<>(logFileBytes, headers, HttpStatus.OK);
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách thuộc tính hàng hóa ra file Excel (.xlsx)")
    public ResponseEntity<byte[]> exportExcel(@RequestBody SearchRequest<GoodsAttributeFilterRequest> request) {
        PageableResponse<GoodsAttributeDto> allData = goodsAttributeService.searchGoodsAttributes(request);
        byte[] excelData = goodsAttributeService.exportToExcel(allData.getContent());

        HttpHeaders headers = new HttpHeaders();
        String today = LocalDate.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        String filename = "goods-attribute-" + today + ".xlsx";

        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(excelData.length);

        return new ResponseEntity<>(excelData, headers, HttpStatus.OK);
    }

    @GetMapping("/template")
    @Operation(summary = "Tải file Excel mẫu (.xlsx) để nhập thuộc tính hàng hóa")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] excelData = goodsAttributeService.generateTemplateExcel();
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Mau_nhap_thuoc_tinh_VTTB.xlsx");
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(excelData.length);
        return new ResponseEntity<>(excelData, headers, HttpStatus.OK);
    }

    @GetMapping("/file/download")
    @Operation(summary = "Tải tệp đính kèm theo key hoặc fileId")
    public ResponseEntity<byte[]> downloadFile(
            @RequestParam(name = "key", required = false) String key,
            @RequestParam(name = "fileId", required = false) Long fileId,
            @RequestParam(name = "filename", required = false) String filename) {
        FileDownloadDto dto = goodsAttributeService.downloadAttachment(key, fileId, filename);
        String encodedFileName = URLEncoder.encode(dto.getFileName(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedFileName);
        return ResponseEntity.ok()
                .headers(headers)
                .body(dto.getContent());
    }

    @GetMapping("/by-goods-category/{goodsCategoryId}")
    @Operation(summary = "Lấy danh sách thuộc tính áp dụng 1 loại hàng hóa ")
    public ResponseEntity<Object> getByGoods(@PathVariable Long goodsCategoryId){
        return ResponseBuilder.ok(goodsAttributeService.getAttributesByGoodsCategoryId(goodsCategoryId));
    }

    @GetMapping("/by-goods/{goodsId}")
    @Operation(summary = "Lấy danh sách thuộc tính áp dụng cho một hàng hóa")
    public ResponseEntity<Object> getByGoodsId(@PathVariable Long goodsId) {
        return ResponseBuilder.ok(goodsAttributeService.getAttributesByGoodsId(goodsId));
    }

}
