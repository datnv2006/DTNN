package com.fis.category.controller;


import com.fis.category.dto.StrategicDto;
import com.fis.category.model.request.StrategicFilterRequest;
import com.fis.category.service.GoodsCategoryService;
import com.fis.category.service.StrategicService;
import com.fis.category.service.WarehouseService;
import com.fis.common.constants.ZoneIdConstants;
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

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/strategic-management")
@Tag(name="StrategicController",description = "quản lý chiến lược")
public class StrategicController {
    private final MessageHelper messageHelper;
    private final StrategicService strategicService;
    private final WarehouseService warehouseService;
    private final GoodsCategoryService goodsCategoryService;

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm (phân trang)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<StrategicFilterRequest> request) {
        return ResponseBuilder.ok(strategicService.searchStrategic(request));
    }

    @GetMapping("/warehouse")
    @Operation(summary = "Lấy danh mục kho")
    public ResponseEntity<Object> getWarehouse() {
        return ResponseBuilder.ok(warehouseService.findAll());
    }

    @GetMapping("/goodsCategory")
    @Operation(summary = "Lấy loại hàng hóa")
    public ResponseEntity<Object> getGoodsCategory() {
        return ResponseBuilder.ok(goodsCategoryService.findAll());
    }

    @GetMapping("/goods/{categoryCode}")
    @Operation(summary = "Lấy tên và mã hàng hóa")
    public ResponseEntity<Object> getGoods(@PathVariable Long categoryCode) {
        return ResponseBuilder.ok(strategicService.goodsNameAndCode(categoryCode));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        strategicService.deleteStrategic(id);
        return ResponseBuilder.okMessage(messageHelper.getMessage("strategic.message.deleteSuccess"));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật")
    public ResponseEntity<Object> update(@RequestBody StrategicDto dto) {
        return ResponseBuilder.ok(strategicService.updateStrategic(dto),
                messageHelper.getMessage("strategic.message.updateSuccess"));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới")
    public ResponseEntity<Object> create(@RequestBody StrategicDto dto) {
        return ResponseBuilder.ok(strategicService.createStrategic(dto),
                messageHelper.getMessage("strategic.message.createSuccess"));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất dữ liệu ra Excel")
    public ResponseEntity<byte[]> exportExcel(@RequestBody SearchRequest<StrategicFilterRequest> request) {
        PageableResponse<StrategicDto> allData = strategicService.searchStrategic(request);
        byte[] excelData = strategicService.exportToExcel(allData.getContent());
        log.info("{}", messageHelper.getMessage("strategic.message.exportSuccess"));

        HttpHeaders headers = new HttpHeaders();
        String today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH)
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        String filename = "strategic-" + today + ".xlsx";

        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(excelData.length);

        return new ResponseEntity<>(excelData, headers, HttpStatus.OK);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập dữ liệu từ Excel (.xlsx) — trùng mã ghi đè")
    public ResponseEntity<Object> importExcel(@RequestPart("file") MultipartFile file) {
        return ResponseBuilder.ok(strategicService.importExcel(file),
                messageHelper.getMessage("strategic.message.importSuccessCount"));
    }

    @GetMapping("/template")
    @Operation(summary = "Tải file Excel mẫu (.xlsx) để nhập chiến lược")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] excelData = strategicService.generateTemplateExcel();
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Mau_Chien_Luoc.xlsx");
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(excelData.length);
        return new ResponseEntity<>(excelData, headers, HttpStatus.OK);
    }
}
