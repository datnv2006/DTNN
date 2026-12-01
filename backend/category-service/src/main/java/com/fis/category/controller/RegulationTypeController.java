package com.fis.category.controller;

import com.fis.category.model.request.RegulationTypeFilterRequest;
import com.fis.category.model.request.RegulationTypeReq;
import com.fis.category.service.RegulationTypeService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.fis.core.helper.MessageHelper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/regulation-type")
@Tag(name = "RegulationType", description = "API quản lý danh mục QCVN-TCVN")
public class RegulationTypeController {
    private final RegulationTypeService regulationTypeService;
    private final MessageHelper messageHelper;

    @Operation(summary = "Tìm kiếm danh sách", description = "Tìm kiếm và phân trang theo filter")
    @PostMapping("/search")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<RegulationTypeFilterRequest> request){
        return ResponseBuilder.ok(regulationTypeService.searchRegulationType(request));
    }

    @Operation(summary = "Xóa", description = "Xóa theo ID")
    @DeleteMapping("/delete/{id}")
    public ResponseEntity<Object> delete(@PathVariable Long id){
        regulationTypeService.deleteRegulationType(id);
        return ResponseBuilder.ok(messageHelper.getMessage("regulationType.delete.success"));
    }

    @Operation(summary = "Cập nhật", description = "Cập nhật thông tin")
    @PutMapping(value = "/update", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Object> update(
            @RequestPart("data") RegulationTypeReq request,
            @RequestPart(value = "files", required = false) List<MultipartFile> files){
        return ResponseBuilder.ok(regulationTypeService.updateRegulationType(request, files), messageHelper.getMessage("regulationType.update.success"));
    }

    @Operation(summary = "Lấy danh sách loại tiêu chuẩn", description = "Trả về các loại: QCVN, TCVN, LUAT, NGHI_DINH, etc.")
    @GetMapping("/standard-types")
    public ResponseEntity<Object> getStandardTypes(){
        return ResponseBuilder.ok(regulationTypeService.getStandardTypes());
    }

    @Operation(summary = "Tạo mới", description = "Tạo mới")
    @PostMapping(value = "/create", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Object> create(
            @RequestPart("data") RegulationTypeReq request,
            @RequestPart(value = "files", required = false) List<MultipartFile> files){
        return ResponseBuilder.ok(regulationTypeService.createRegulationType(request, files), messageHelper.getMessage("regulationType.create.success"));
    }

    @Operation(summary = "Import từ Excel", description = "Import danh sách loại văn bản từ file Excel")
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Object> importFromExcel(@RequestPart("file") MultipartFile file) {
        return ResponseBuilder.ok(regulationTypeService.importFromExcel(file));
    }

    @Operation(summary = "Tải template Excel", description = "Download file template Excel để import")
    @GetMapping("/import-template")
    public ResponseEntity<byte[]> downloadImportTemplate() {
        byte[] templateBytes = regulationTypeService.generateImportTemplate();
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=Mau-nhap-danh-muc-QCVN-TCVN.xlsx")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(templateBytes);
    }

    @Operation(summary = "Export ra Excel", description = "Xuất danh sách loại văn bản ra file Excel")
    @PostMapping("/export")
    public ResponseEntity<byte[]> exportToExcel(@RequestBody SearchRequest<RegulationTypeFilterRequest> request) {
        byte[] excelBytes = regulationTypeService.exportToExcel(request);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=regulation_type_export.xlsx")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(excelBytes);
    }

    @Operation(summary = "Download file đính kèm theo Document ID", description = "Tải file tài liệu đính kèm của danh mục QCVN-TCVN")
    @GetMapping("/attachments/{documentId}/download")
    public ResponseEntity<byte[]> downloadAttachment(@PathVariable Long documentId) {
        return regulationTypeService.downloadAttachment(documentId)
                .map(dto -> {
                    String encodedFileName = URLEncoder.encode(dto.getFileName(), StandardCharsets.UTF_8)
                            .replace("+", "%20");
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
                    headers.set(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename*=UTF-8''" + encodedFileName);
                    return ResponseEntity.ok()
                            .headers(headers)
                            .body(dto.getContent());
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @Operation(summary = "Lấy danh sách loại tiêu chuẩn", description = "Trả về các loại: QCVN, TCVN, LUAT, NGHI_DINH, etc.")
    @GetMapping("/by-goods-category/{goodsCategoryId}")
    public ResponseEntity<Object> getByCategory(@PathVariable Long goodsCategoryId){
        return ResponseBuilder.ok(regulationTypeService.getAllByGoodsCategoryId(goodsCategoryId));
    }
}

