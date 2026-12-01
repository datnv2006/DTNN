package com.fis.inventory.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.dto.MinistryQualityCheckDto;
import com.fis.inventory.model.request.MinistryQualityCheckFilterRequest;
import com.fis.inventory.service.MinistryQualityCheckService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** API quản lý kiểm tra chất lượng hàng DTQG của bộ, ngành. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/ministry-quality-check")
@Tag(name = "MinistryQualityCheckController", description = "Quản lý chất lượng hàng DTQG của bộ, ngành")
public class MinistryQualityCheckController {

    private final MinistryQualityCheckService ministryQualityCheckService;

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm kết quả kiểm tra chất lượng hàng DTQG của bộ, ngành có phân trang")
    public ResponseEntity<Object> search(
            @RequestBody SearchRequest<MinistryQualityCheckFilterRequest> request) {
        return ResponseBuilder.ok(ministryQualityCheckService.search(request));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất toàn bộ kết quả kiểm tra theo điều kiện lọc ra Excel, không phân trang")
    public ResponseEntity<byte[]> export(
            @RequestBody SearchRequest<MinistryQualityCheckFilterRequest> request) {
        return excelResponse(ministryQualityCheckService.export(request), "bn-chat-luong.xlsx");
    }

    @GetMapping("/import-template")
    @Operation(summary = "Tải file Excel mẫu nhập kết quả kiểm tra chất lượng Bộ/ngành")
    public ResponseEntity<byte[]> importTemplate() {
        return excelResponse(ministryQualityCheckService.importTemplate(), "bn-chat-luong_mau.xlsx");
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập kết quả kiểm tra chất lượng từ file Excel")
    public ResponseEntity<?> importFile(@RequestPart("file") MultipartFile file) {
        var outcome = ministryQualityCheckService.importFile(file);
        if (outcome.result().getErrorCount() == 0) {
            return ResponseBuilder.ok(outcome.result());
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"bn-chat-luong_ket-qua-nhap.xlsx\"")
                .header("X-Imported-Count", Integer.toString(outcome.result().getImported()))
                .header("X-Total-Count", Integer.toString(outcome.result().getTotal()))
                .header("X-Error-Count", Integer.toString(outcome.result().getErrorCount()))
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(outcome.errorWorkbook());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết kết quả kiểm tra chất lượng theo ID")
    public ResponseEntity<Object> getById(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(ministryQualityCheckService.getById(id));
    }

    @PostMapping(value = "/create", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Thêm kết quả kiểm tra chất lượng kèm tệp đính kèm",
            description = "Gửi multipart/form-data gồm part JSON `data` và tùy chọn nhiều part `files`. "
                    + "Tệp được lưu cùng bản ghi và trả về trong attachments.")
    public ResponseEntity<Object> create(
            @RequestPart("data") MinistryQualityCheckDto dto,
            @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return ResponseBuilder.ok(ministryQualityCheckService.create(dto, files));
    }

    @PutMapping(value = "/update", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Cập nhật kết quả kiểm tra chất lượng và tệp đính kèm",
            description = "Gửi multipart/form-data gồm part JSON `data` và tùy chọn nhiều part `files`. "
                    + "Trong data.attachments, gửi lại documentId của tệp cần giữ; mục mới để documentId null "
                    + "và ghép với files theo thứ tự. Tệp cũ bị lược khỏi danh sách sẽ bị xóa.")
    public ResponseEntity<Object> update(
            @RequestPart("data") MinistryQualityCheckDto dto,
            @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return ResponseBuilder.ok(ministryQualityCheckService.update(dto, files));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa kết quả kiểm tra chất lượng")
    public ResponseEntity<Object> delete(@PathVariable("id") Long id) {
        ministryQualityCheckService.delete(id);
        return ResponseBuilder.ok();
    }

    private ResponseEntity<byte[]> excelResponse(byte[] content, String fileName) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(content);
    }
}
