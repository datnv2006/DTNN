package com.fis.category.controller;

import com.fis.category.dto.PreservationCriteriaDto;
import com.fis.category.model.request.PreservationCriteriaFilterRequest;
import com.fis.category.service.PreservationCriteriaService;
import com.fis.common.model.request.SearchRequest;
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
import java.util.List;

/**
 * Controller quản lý danh mục Chỉ tiêu sổ bảo quản (PRESERVATION_CRITERIA + PRESERVATION_CRITERIA_VALUE).
 *
 * @author system
 * @since 2026-09-08
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/preservation-criteria")
@Tag(name = "PreservationCriteriaController", description = "Quản lý danh mục Chỉ tiêu sổ bảo quản")
public class PreservationCriteriaController {

    private final PreservationCriteriaService preservationCriteriaService;
    private final MessageHelper messageHelper;

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết chỉ tiêu sổ bảo quản theo ID")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(preservationCriteriaService.getPreservationCriteriaById(id));
    }

    @GetMapping("/regulation-preview")
    @Operation(summary = "Xem trước QCVN/TCVN tự điền theo mặt hàng (id hoặc tên)")
    public ResponseEntity<Object> regulationPreview(@RequestParam(required = false) Long goodsId,
                                                    @RequestParam(required = false) String goodsName) {
        return ResponseBuilder.ok(preservationCriteriaService.previewRegulation(goodsId, goodsName));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm chỉ tiêu sổ bảo quản (phân trang & lọc)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<PreservationCriteriaFilterRequest> request) {
        return ResponseBuilder.ok(preservationCriteriaService.searchPreservationCriteria(request));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới chỉ tiêu sổ bảo quản")
    public ResponseEntity<Object> create(@RequestBody PreservationCriteriaDto dto) {
        return ResponseBuilder.ok(preservationCriteriaService.addNewPreservationCriteria(dto),
                messageHelper.getMessage("preservationCriteria.create.success"));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật chỉ tiêu sổ bảo quản")
    public ResponseEntity<Object> update(@RequestBody PreservationCriteriaDto dto) {
        return ResponseBuilder.ok(preservationCriteriaService.updatePreservationCriteria(dto),
                messageHelper.getMessage("preservationCriteria.update.success"));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa mềm chỉ tiêu sổ bảo quản (chuyển trạng thái 0)")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        preservationCriteriaService.deletePreservationCriteria(id);
        return ResponseBuilder.okMessage(messageHelper.getMessage("preservationCriteria.delete.success"));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập dữ liệu từ file Excel (.xlsx) — trùng mã đã có thì dòng lỗi, không ghi đè; dòng lỗi ghi vào file kết quả")
    public ResponseEntity<byte[]> importExcel(@RequestPart("file") MultipartFile file) {
        PreservationCriteriaService.ImportResultDto result = preservationCriteriaService.importExcel(file);
        byte[] excelData = result.getFileData();

        HttpHeaders headers = new HttpHeaders();
        String today = LocalDate.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        String filename = "import-result-" + today + ".xlsx";

        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(excelData.length);
        
        headers.set("Access-Control-Expose-Headers",
                "X-Import-Has-Error, X-Import-Created, X-Import-Updated, X-Import-Failed");
        headers.set("X-Import-Has-Error", String.valueOf(result.isHasError()));
        headers.set("X-Import-Created", String.valueOf(result.getCreatedCount()));
        headers.set("X-Import-Updated", String.valueOf(result.getUpdatedCount()));
        headers.set("X-Import-Failed", String.valueOf(result.getFailedCount()));

        return new ResponseEntity<>(excelData, headers, HttpStatus.OK);
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách chỉ tiêu sổ bảo quản ra file Excel (.xlsx)")
    public ResponseEntity<byte[]> exportExcel(@RequestBody SearchRequest<PreservationCriteriaFilterRequest> request) {
        List<PreservationCriteriaDto> allData = preservationCriteriaService.findAllPreservationCriteriaForExport(request);
        byte[] excelData = preservationCriteriaService.exportToExcel(allData);

        HttpHeaders headers = new HttpHeaders();
        String filename = "Danh-muc-cong-viec-bao-quan.xlsx";

        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(excelData.length);

        return new ResponseEntity<>(excelData, headers, HttpStatus.OK);
    }

    @GetMapping("/import-template")
    @Operation(summary = "Tải file Excel mẫu (.xlsx) để nhập chỉ tiêu sổ bảo quản")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] excelData = preservationCriteriaService.generateTemplateExcel();
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Mau_nhap_chi_tieu_so_bao_quan.xlsx");
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(excelData.length);
        return new ResponseEntity<>(excelData, headers, HttpStatus.OK);
    }
}
