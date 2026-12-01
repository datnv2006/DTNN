package com.fis.category.controller;

import com.business.common.constants.DocContextKeys;
import com.fis.category.dto.DocTypeDto;
import com.fis.category.model.request.DocTypeCopyConfigRequest;
import com.fis.category.model.request.DocTypeFilterRequest;
import com.fis.category.service.DocTypeService;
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
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * @author system
 * @since 2026-07-28
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/doc-type")
@Tag(name = "DocTypeController", description = "Quản lý danh mục Loại chứng từ")
public class DocTypeController {

    private final DocTypeService docTypeService;
    private final MessageHelper messageHelper;

    @GetMapping("/tree")
    @Operation(summary = "Danh sách biểu mẫu gọn (code, name, status) — dùng cho sidebar/cây, không kèm configCount")
    public ResponseEntity<Object> tree() {
        return ResponseBuilder.ok(docTypeService.listDocTypesLite());
    }

    @GetMapping("/context-keys")
    @Operation(summary = "Khoá ngữ cảnh runtime tự cấp (DIRECTION, METHOD…) — tham số trường/lưới được trỏ vào, A→Z")
    public ResponseEntity<Object> contextKeys() {
        return ResponseBuilder.ok(DocContextKeys.ALL.stream().sorted().toList());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(docTypeService.getDocTypeById(id));
    }

    @GetMapping("/code/{code}")
    @Operation(summary = "Lấy chi tiết theo mã chứng từ")
    public ResponseEntity<Object> getByCode(@PathVariable String code) {
        return ResponseBuilder.ok(docTypeService.getDocTypeByCode(code));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm (phân trang)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<DocTypeFilterRequest> request) {
        return ResponseBuilder.ok(docTypeService.searchDocTypes(request));
    }

    @GetMapping("/template")
    @Operation(summary = "Tải file mẫu")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] template = docTypeService.downloadTemplate();

        HttpHeaders headers = new HttpHeaders();
        headers.set(
                HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=Mau-nhap-danh-muc-chung-tu.xlsx"
        );
        headers.setContentType(
                MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                )
        );
        headers.setContentLength(template.length);

        return new ResponseEntity<>(template, headers, HttpStatus.OK);
    }
    @PostMapping("/create")
    @Operation(summary = "Thêm mới")
    public ResponseEntity<Object> create(@RequestBody DocTypeDto dto) {
        return ResponseBuilder.ok(docTypeService.addNewDocType(dto),
                messageHelper.getMessage("docType.create.success"));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật")
    public ResponseEntity<Object> update(@RequestBody DocTypeDto dto) {
        return ResponseBuilder.ok(docTypeService.updateDocType(dto),
                messageHelper.getMessage("docType.update.success"));
    }

    @PutMapping("/update-config")
    @Operation(summary = "Lưu phần cấu hình chứng từ (thông tin chung chỉ đọc)")
    public ResponseEntity<Object> updateConfig(@RequestBody DocTypeDto dto) {
        return ResponseBuilder.ok(docTypeService.updateDocTypeConfig(dto),
                messageHelper.getMessage("docType.config.update.success"));
    }

    @GetMapping("/copy-targets/{code}")
    @Operation(summary = "Chứng từ có thể làm đích nhân bản cấu hình từ chứng từ gốc")
    public ResponseEntity<Object> copyTargets(@PathVariable String code) {
        return ResponseBuilder.ok(docTypeService.listCopyTargets(code));
    }

    @PostMapping("/copy-config")
    @Operation(summary = "Nhân bản cấu hình sang chứng từ đã có (không tạo chứng từ mới)")
    public ResponseEntity<Object> copyConfig(@RequestBody DocTypeCopyConfigRequest request) {
        return ResponseBuilder.ok(
                docTypeService.copyDocTypeConfig(request.getSourceCode(), request.getTargetCode()),
                messageHelper.getMessage("docType.copyConfig.success"));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        docTypeService.deleteDocType(id);
        return ResponseBuilder.okMessage(messageHelper.getMessage("docType.delete.success"));
    }

    @PutMapping("/refresh-cache")
    @Operation(summary = "Xóa cache in-memory của DocType (dùng khi sửa DB trực tiếp)")
    public ResponseEntity<Object> refreshCache() {
        docTypeService.refreshCache();
        return ResponseBuilder.okMessage(messageHelper.getMessage("docType.refreshCache.success"));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập dữ liệu từ Excel (.xlsx/.xls) — trùng mã với bản ghi đã có thì báo lỗi, không ghi đè")
    public ResponseEntity<Object> importExcel(@RequestPart("file") MultipartFile file) {
        var saved = docTypeService.importExcel(file);
        return ResponseBuilder.ok(saved,
                messageHelper.getMessage("docType.import.success", saved.size()));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất dữ liệu ra Excel")
    public ResponseEntity<byte[]> exportExcel(
            @RequestBody SearchRequest<DocTypeFilterRequest> request) {

        log.info("Bắt đầu export danh sách DocType");

        byte[] excelData = docTypeService.exportToExcel(request);

        log.info("{}", messageHelper.getMessage("docType.export.success"));

        HttpHeaders headers = new HttpHeaders();

        String today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));

        String filename = "doc-type-" + today + ".xlsx";

        headers.set(
                HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=" + filename
        );

        headers.setContentType(
                MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                )
        );

        headers.setContentLength(excelData.length);

        return new ResponseEntity<>(
                excelData,
                headers,
                HttpStatus.OK
        );
    }
}
