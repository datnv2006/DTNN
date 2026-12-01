package com.fis.category.controller;

import com.fis.category.dto.WarehouseDto;
import com.fis.category.model.request.WarehouseFilterRequest;
import com.fis.category.service.WarehouseService;
import com.fis.category.service.WarehouseAttachmentService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.web.bind.annotation.*;

/**
 * @author system
 * @since 2026-07-21
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/warehouse")
@Tag(name = "WarehouseController", description = "Quản lý danh mục kho phân cấp")
public class WarehouseController {

    private final WarehouseService warehouseService;
    private final WarehouseAttachmentService warehouseAttachmentService;
    private final MessageHelper messageHelper;

    @GetMapping("/tree")
    @Operation(summary = "Lấy cây danh mục kho")
    public ResponseEntity<Object> getTree() {
        return ResponseBuilder.ok(warehouseService.getTree());
    }

    @GetMapping("/lookup")
    @Operation(summary = "Danh sách chọn kho (đang hoạt động) cho ô chọn của form động",
            description = "Trả [{id, code, name, whLevel}]. level=SITE,BUILDING để lọc theo cấp; bỏ trống = mọi cấp. "
                    + "Dùng cho điểm kết nối API_WAREHOUSE_LOOKUP (VALUE_FIELD=id, LABEL_FIELD=name).")
    public ResponseEntity<Object> lookup(@RequestParam(value = "level", required = false) java.util.List<String> level) {
        return ResponseBuilder.ok(warehouseService.lookup(level));
    }

    @GetMapping("/ministries")
    @Operation(summary = "Danh sách Bộ/ngành quản lý cho combobox của Danh mục kho")
    public ResponseEntity<Object> ministries() {
        return ResponseBuilder.ok(warehouseService.getMinistries());
    }
    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm (phẳng, phân trang)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<WarehouseFilterRequest> request) {
        return ResponseBuilder.ok(warehouseService.searchWarehouses(request));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới")
    public ResponseEntity<Object> create(@RequestBody WarehouseDto dto) {
        return ResponseBuilder.ok(warehouseService.addNewWarehouse(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật")
    public ResponseEntity<Object> update(@RequestBody WarehouseDto dto) {
        return ResponseBuilder.ok(warehouseService.updateWarehouse(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa (chặn nếu còn kho con)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        warehouseService.deleteWarehouse(id);
        return ResponseBuilder.ok(messageHelper.getMessage("warehouse.delete.success"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(warehouseService.getWarehouseById(id));
    }

    @GetMapping("/import/template")
    @Operation(summary = "Tải file Excel mẫu theo cấp kho")
    public ResponseEntity<byte[]> downloadTemplate(@RequestParam String level) {
        byte[] data = warehouseService.downloadImportTemplate(level);
        String slug = switch (level.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "DEPT" -> "cuc";
            case "BRANCH" -> "chi-cuc";
            case "SITE" -> "diem-kho";
            case "BUILDING" -> "nha-kho";
            case "COMPARTMENT" -> "ngan";
            case "LOT" -> "lo";
            default -> "warehouse";
        };
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=mau-danh-muc-kho-" + slug + ".xlsx")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(data.length)
                .body(data);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Xem trước hoặc xác nhận nhập Excel theo cấp kho")
    public ResponseEntity<Object> importExcel(@RequestParam String level,
                                               @RequestParam(defaultValue = "false") boolean apply,
                                               @RequestPart("file") MultipartFile file) {
        return ResponseBuilder.ok(warehouseService.importExcel(level, file, apply));
    }

    @GetMapping("/export")
    @Operation(summary = "Xuất danh mục kho ra Excel theo từ khóa tìm kiếm")
    public ResponseEntity<byte[]> export(
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "false") boolean showInactive,
            @RequestParam(defaultValue = "BTC") String ministryCode) {
        byte[] data = warehouseService.exportToExcel(keyword, showInactive, ministryCode);
        String exportDate = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                .format(DateTimeFormatter.BASIC_ISO_DATE);
        String filename = "danh-muc-kho-" + exportDate + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(data.length)
                .body(data);
    }

    @PostMapping(value = "/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Lưu file đính kèm cho kho")
    public ResponseEntity<Object> uploadAttachments(@PathVariable Long id,
                                                     @RequestPart("files") List<MultipartFile> files) {
        return ResponseBuilder.ok(warehouseAttachmentService.upload(id, files));
    }

    @GetMapping("/{id}/attachments")
    @Operation(summary = "Lấy danh sách file đính kèm của kho")
    public ResponseEntity<Object> getAttachments(@PathVariable Long id) {
        return ResponseBuilder.ok(warehouseAttachmentService.list(id));
    }

    @GetMapping("/attachments/{attachmentId}/download")
    @Operation(summary = "Tải file đính kèm")
    public ResponseEntity<byte[]> downloadAttachment(@PathVariable Long attachmentId) {
        var file = warehouseAttachmentService.download(attachmentId);
        MediaType type;
        try {
            type = file.contentType() == null ? MediaType.APPLICATION_OCTET_STREAM
                    : MediaType.parseMediaType(file.contentType());
        } catch (Exception ignored) {
            type = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.fileName() + "\"")
                .contentType(type).contentLength(file.content().length).body(file.content());
    }

    @DeleteMapping("/attachments/{attachmentId}")
    @Operation(summary = "Xóa file đính kèm")
    public ResponseEntity<Object> deleteAttachment(@PathVariable Long attachmentId) {
        warehouseAttachmentService.delete(attachmentId);
        return ResponseBuilder.ok(messageHelper.getMessage("warehouse.attachment.delete.success"));
    }

    @GetMapping("/{id}/layout")
    @Operation(summary = "Lấy Sơ đồ kho của Nhà kho (null nếu chưa có); tải về qua /attachments/{fileId}/download")
    public ResponseEntity<Object> getLayout(@PathVariable Long id) {
        return ResponseBuilder.ok(warehouseAttachmentService.getLayout(id));
    }

    @PostMapping(value = "/{id}/layout", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Thay Sơ đồ kho của Nhà kho (PNG, JPG, PDF, tối đa 20 MB)")
    public ResponseEntity<Object> uploadLayout(@PathVariable Long id, @RequestPart("file") MultipartFile file) {
        return ResponseBuilder.ok(warehouseAttachmentService.replaceLayout(id, file));
    }

    @DeleteMapping("/{id}/layout")
    @Operation(summary = "Gỡ Sơ đồ kho của Nhà kho")
    public ResponseEntity<Object> deleteLayout(@PathVariable Long id) {
        warehouseAttachmentService.deleteLayout(id);
        return ResponseBuilder.ok(messageHelper.getMessage("warehouse.attachment.delete.success"));
    }
}
