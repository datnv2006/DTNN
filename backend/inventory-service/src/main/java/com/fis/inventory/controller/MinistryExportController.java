package com.fis.inventory.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.model.request.MinistryExportFilterRequest;
import com.fis.inventory.model.request.MinistryExportReq;
import com.fis.inventory.service.MinistryExportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

@RestController
@RequiredArgsConstructor
@RequestMapping("/ministry-export")
@Tag(name = "MinistryExportController", description = "Xuất hàng từ các Bộ/Ngành")
public class MinistryExportController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final MinistryExportService service;

    @PostMapping("/search")
    @Operation(summary = "Danh sách phân trang")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<MinistryExportFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết một bản ghi")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(service.getById(id));
    }

    @PostMapping
    @Operation(summary = "Thêm mới (chặn cứng vượt tồn, trừ lô FIFO)")
    public ResponseEntity<Object> create(@RequestBody MinistryExportReq request) {
        return ResponseBuilder.ok(service.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Sửa (giữ MOVEMENT_ID, Ngày tạo, Người tạo)")
    public ResponseEntity<Object> update(@PathVariable Long id, @RequestBody MinistryExportReq request) {
        return ResponseBuilder.ok(service.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Xóa cứng (hoàn kho, xóa dòng sổ kho)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseBuilder.ok();
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất Excel theo bộ lọc hiện tại")
    public ResponseEntity<byte[]> export(@RequestBody MinistryExportFilterRequest filter) {
        return file(service.export(filter), "xuat-hang-bo-nganh.xlsx");
    }

    @GetMapping("/template")
    @Operation(summary = "Tải file mẫu bn-xuat-hang_mau.xlsx")
    public ResponseEntity<byte[]> template() {
        return file(service.template(), "bn-xuat-hang_mau.xlsx");
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập từ file Excel")
    public ResponseEntity<Object> importFile(@RequestPart("file") MultipartFile file) {
        return ResponseBuilder.ok(service.importFile(file));
    }

    private static ResponseEntity<byte[]> file(byte[] content, String name) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString())
                .contentType(XLSX).body(content);
    }
}
