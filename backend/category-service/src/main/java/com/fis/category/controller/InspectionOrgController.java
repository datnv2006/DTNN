package com.fis.category.controller;

import com.fis.category.dto.InspectionOrgDto;
import com.fis.category.model.request.InspectionOrgFilterRequest;
import com.fis.category.model.response.FileDownloadDto;
import com.fis.category.service.InspectionOrgService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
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

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * API Tổ chức đánh giá sự phù hợp (Danh mục). URL cuối: {@code /category/api/inspection-org/...}.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/inspection-org")
@Tag(name = "InspectionOrgController", description = "Quản lý tổ chức đánh giá sự phù hợp")
public class InspectionOrgController {

    private static final String TEMPLATE_FILE_NAME = "dm-to-chuc-danh-gia-su-phu-hop_mau.xlsx";
    private static final String EXPORT_FILE_NAME = "Quan-ly-to-chuc-danh-gia-su-phu-hop.xlsx";

    private final InspectionOrgService inspectionOrgService;
    private final MessageHelper messageHelper;

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm tổ chức đánh giá sự phù hợp")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<InspectionOrgFilterRequest> request) {
        return ResponseBuilder.ok(inspectionOrgService.searchInspectionOrg(request));
    }

    @GetMapping("/{id:\\d+}")
    @Operation(summary = "Lấy chi tiết tổ chức đánh giá sự phù hợp")
    public ResponseEntity<Object> getById(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(inspectionOrgService.getInspectionOrgById(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới tổ chức đánh giá sự phù hợp")
    public ResponseEntity<Object> create(@RequestBody InspectionOrgDto dto) {
        return ResponseBuilder.ok(inspectionOrgService.createInspectionOrg(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật tổ chức đánh giá sự phù hợp (chỉ bản ghi Hiệu lực)")
    public ResponseEntity<Object> update(@RequestBody InspectionOrgDto dto) {
        return ResponseBuilder.ok(inspectionOrgService.updateInspectionOrg(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa mềm: chuyển tổ chức sang Hết hiệu lực")
    public ResponseEntity<Object> delete(@PathVariable("id") Long id) {
        inspectionOrgService.deleteInspectionOrg(id);
        return ResponseBuilder.okMessage(messageHelper.getMessage("inspectionOrg.delete.success"));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập dữ liệu từ Excel (.xlsx/.xls); trùng MST thì ghi đè")
    public ResponseEntity<Object> importExcel(@RequestParam("file") MultipartFile file) {
        return ResponseBuilder.ok(inspectionOrgService.importExcel(file),
                messageHelper.getMessage("inspectionOrg.import.success"));
    }

    @GetMapping("/areas")
    @Operation(summary = "Danh sách Tỉnh/Thành phố (level=TINH) hoặc Phường/Xã (level=XA) từ danh mục địa bàn SYNC_AREA")
    public ResponseEntity<Object> areas(@RequestParam("level") String level) {
        return ResponseBuilder.ok(inspectionOrgService.listAreas(level));
    }

    @GetMapping("/template")
    @Operation(summary = "Tải file mẫu import Excel")
    public ResponseEntity<byte[]> downloadTemplate() {
        return excel(inspectionOrgService.downloadTemplate(), TEMPLATE_FILE_NAME);
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất Excel toàn bộ bản ghi khớp bộ lọc (bỏ qua phân trang)")
    public ResponseEntity<byte[]> exportExcel(@RequestBody SearchRequest<InspectionOrgFilterRequest> request) {
        return excel(inspectionOrgService.exportExcel(request), EXPORT_FILE_NAME);
    }

    @GetMapping("/file/download")
    @Operation(summary = "Tải tệp đính kèm của tổ chức đánh giá sự phù hợp")
    public ResponseEntity<byte[]> downloadAttachment(
            @RequestParam(name = "fileId", required = false) Long fileId,
            @RequestParam(name = "path", required = false) String path,
            @RequestParam(name = "filename", required = false) String filename) {
        FileDownloadDto dto = inspectionOrgService.downloadAttachment(fileId, path, filename);
        String encoded = URLEncoder.encode(dto.getFileName(), StandardCharsets.UTF_8).replace("+", "%20");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded);
        return ResponseEntity.ok().headers(headers).body(dto.getContent());
    }

    private static ResponseEntity<byte[]> excel(byte[] data, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(data.length);
        return new ResponseEntity<>(data, headers, HttpStatus.OK);
    }
}
