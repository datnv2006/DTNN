package com.fis.inventory.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.dto.DocRegisterDto;
import com.fis.inventory.model.request.DocRegisterFilterRequest;
import com.fis.inventory.service.DocRegisterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** API màn "Quản lý chứng thư" (DOC_REGISTER) của phân hệ Quản lý chất lượng hàng. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/doc-register")
@Tag(name = "DocRegisterController", description = "Quản lý chứng thư (chứng thư giám định, phiếu ATTP, giấy tờ chất lượng khác)")
public class DocRegisterController {

    /** Tên file xuất = tên danh sách của màn hình, tiếng Việt không dấu, các chữ nối bằng '-' (md dòng 63). */
    static final String EXPORT_FILE_NAME = "Quan-ly-chung-thu.xlsx";
    static final String TEMPLATE_FILE_NAME = "tra-cuu-chung-tu_mau.xlsx";

    private final DocRegisterService docRegisterService;

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm chứng thư có phân trang")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<DocRegisterFilterRequest> request) {
        return ResponseBuilder.ok(docRegisterService.search(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết chứng thư (kèm tệp đính kèm)")
    public ResponseEntity<Object> getById(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(docRegisterService.getById(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới chứng thư")
    public ResponseEntity<Object> create(@RequestBody DocRegisterDto dto) {
        return ResponseBuilder.ok(docRegisterService.create(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật chứng thư (chặn khi đã Hết hiệu lực)")
    public ResponseEntity<Object> update(@RequestBody DocRegisterDto dto) {
        return ResponseBuilder.ok(docRegisterService.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa mềm chứng thư (Hiệu lực → Hết hiệu lực)")
    public ResponseEntity<Object> delete(@PathVariable("id") Long id) {
        docRegisterService.delete(id);
        return ResponseBuilder.ok();
    }

    @GetMapping("/tree")
    @Operation(summary = "Cây Loại hàng / Tên hàng kèm số lượng chứng thư")
    public ResponseEntity<Object> getTree() {
        return ResponseBuilder.ok(docRegisterService.getTree());
    }

    @GetMapping("/options")
    @Operation(summary = "Nguồn combobox của màn: Loại chứng từ, Số hợp đồng, Điểm kho, NCC, Tổ chức giám định, Loại hàng, Tên hàng, Gói thầu, Chi cục đăng nhập")
    public ResponseEntity<Object> getOptions() {
        return ResponseBuilder.ok(docRegisterService.getOptions());
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách chứng thư ra Excel (theo đúng điều kiện lọc, không phân trang)")
    public ResponseEntity<byte[]> export(@RequestBody SearchRequest<DocRegisterFilterRequest> request) {
        return excelResponse(docRegisterService.exportList(request), EXPORT_FILE_NAME);
    }

    @GetMapping("/import-template")
    @Operation(summary = "Tải file Excel mẫu để nhập chứng thư")
    public ResponseEntity<byte[]> importTemplate() {
        return excelResponse(docRegisterService.importTemplate(), TEMPLATE_FILE_NAME);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập chứng thư từ file .xlsx/.xls — cột theo nhãn, trùng số thì ghi đè, dòng lỗi báo kèm lý do",
            description = "Part 'attachments' (không bắt buộc): các tệp đính kèm; cột 'File tài liệu đính kèm' của từng dòng "
                    + "ghi tên tệp (cách nhau bằng dấu phẩy).")
    public ResponseEntity<Object> importFile(@RequestPart("file") MultipartFile file,
                                             @RequestPart(value = "attachments", required = false)
                                             List<MultipartFile> attachments) {
        return ResponseBuilder.ok(docRegisterService.importFile(file, attachments));
    }

    /**
     * Đóng gói mảng byte thành file tải về. Thiếu {@code Content-Disposition} thì trình duyệt lưu file với tên endpoint
     * ({@code export}) và không có đuôi .xlsx.
     */
    private ResponseEntity<byte[]> excelResponse(byte[] content, String fileName) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(content);
    }
}
