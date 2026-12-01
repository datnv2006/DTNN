package com.fis.category.controller;

import com.fis.category.dto.DossierTypeDto;
import com.fis.category.model.request.DossierTypeFilterRequest;
import com.fis.category.service.DossierTypeService;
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

import java.time.ZoneId;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * @author system
 * @since 2026-07-28
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/dossier-type")
@Tag(name = "DossierTypeController", description = "Quản lý danh mục Loại hồ sơ")
public class DossierTypeController {

    private final DossierTypeService dossierTypeService;
    private final MessageHelper messageHelper;

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(dossierTypeService.getDossierTypeById(id));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm (phân trang)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<DossierTypeFilterRequest> request) {
        return ResponseBuilder.ok(dossierTypeService.searchDossierTypes(request));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới")
    public ResponseEntity<Object> create(@RequestBody DossierTypeDto dto) {
        return ResponseBuilder.ok(dossierTypeService.addNewDossierType(dto),
                messageHelper.getMessage("dossierType.create.success"));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật")
    public ResponseEntity<Object> update(@RequestBody DossierTypeDto dto) {
        return ResponseBuilder.ok(dossierTypeService.updateDossierType(dto),
                messageHelper.getMessage("dossierType.update.success"));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        dossierTypeService.deleteDossierType(id);
        return ResponseBuilder.okMessage(messageHelper.getMessage("dossierType.delete.success"));
    }

    @GetMapping("/active")
    @Operation(summary = "Lấy danh sách đang hoạt động (nguồn dropdown cho Loại tài liệu)")
    public ResponseEntity<Object> getActive() {
        return ResponseBuilder.ok(dossierTypeService.getActiveDossierTypes());
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập dữ liệu từ Excel (.xlsx) — trùng mã ghi đè")
    public ResponseEntity<Object> importExcel(@RequestPart("file") MultipartFile file) {
        return ResponseBuilder.ok(dossierTypeService.importExcel(file),
                messageHelper.getMessage("dossierType.import.success"));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất dữ liệu ra Excel")
    public ResponseEntity<byte[]> exportExcel(@RequestBody SearchRequest<DossierTypeFilterRequest> request) {
        PageableResponse<DossierTypeDto> allData = dossierTypeService.searchDossierTypes(request);
        byte[] excelData = dossierTypeService.exportToExcel(allData.getContent());
        log.info("{}", messageHelper.getMessage("dossierType.export.success"));

        HttpHeaders headers = new HttpHeaders();
        String today = LocalDate.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        String filename = "dossier-type-" + today + ".xlsx";

        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(excelData.length);

        return new ResponseEntity<>(excelData, headers, HttpStatus.OK);
    }
}
