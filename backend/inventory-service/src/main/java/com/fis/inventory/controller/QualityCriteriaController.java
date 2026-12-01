package com.fis.inventory.controller;

import com.fis.inventory.dto.QualityCriteriaItemDto;
import com.fis.inventory.dto.QualityCriteriaSetDto;
import com.fis.inventory.model.request.QualityCriteriaSetFilterRequest;
import com.fis.inventory.service.QualityCriteriaService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * API danh mục Bộ chỉ tiêu chất lượng.
 *
 * <p>Phục vụ 2 màn của phân hệ Quản lý chất lượng ("Chỉ tiêu chất lượng" và "Chỉ tiêu kho" — cùng
 * bảng, tách nhau bằng {@code criteriaGroup}) và là nguồn cho dropdown "Bộ chỉ tiêu" + lưới chỉ
 * tiêu của màn Phiếu KTCL ({@code QUALITY_INSPECTION_DETAIL.CRITERIA_ITEM_ID} trỏ về
 * {@code QUALITY_CRITERIA_ITEM}).</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/quality-criteria")
@Tag(name = "QualityCriteriaController", description = "Danh mục bộ chỉ tiêu chất lượng")
public class QualityCriteriaController {

    private final QualityCriteriaService qualityCriteriaService;

    @GetMapping("/sets")
    @Operation(summary = "Danh sách bộ chỉ tiêu đang hiệu lực — chưa xóa và chưa quá Ngày hết hiệu lực (lọc theo loại hàng nếu có)")
    public ResponseEntity<Object> getActiveSets(
            @RequestParam(value = "goodsCategoryId", required = false) Long goodsCategoryId) {
        return ResponseBuilder.ok(qualityCriteriaService.getActiveSets(goodsCategoryId));
    }

    @PostMapping("/sets/search")
    @Operation(summary = "Tìm kiếm bộ chỉ tiêu có phân trang")
    public ResponseEntity<Object> searchSets(
            @RequestBody SearchRequest<QualityCriteriaSetFilterRequest> request) {
        return ResponseBuilder.ok(qualityCriteriaService.searchSets(request));
    }

    @GetMapping("/sets/{criteriaSetId}")
    @Operation(summary = "Chi tiết một bộ chỉ tiêu")
    public ResponseEntity<Object> getSetById(@PathVariable("criteriaSetId") Long criteriaSetId) {
        return ResponseBuilder.ok(qualityCriteriaService.getSetById(criteriaSetId));
    }

    @PostMapping("/sets/create")
    @Operation(summary = "Thêm mới bộ chỉ tiêu")
    public ResponseEntity<Object> createSet(@RequestBody QualityCriteriaSetDto dto) {
        return ResponseBuilder.ok(qualityCriteriaService.createSet(dto));
    }

    @PutMapping("/sets/update")
    @Operation(summary = "Cập nhật bộ chỉ tiêu")
    public ResponseEntity<Object> updateSet(@RequestBody QualityCriteriaSetDto dto) {
        return ResponseBuilder.ok(qualityCriteriaService.updateSet(dto));
    }

    @DeleteMapping("/sets/delete/{criteriaSetId}")
    @Operation(summary = "Xóa mềm bộ chỉ tiêu (bộ không còn hiển thị trong danh sách, không chuyển sang Hết hiệu lực)")
    public ResponseEntity<Object> deleteSet(@PathVariable("criteriaSetId") Long criteriaSetId) {
        qualityCriteriaService.deleteSet(criteriaSetId);
        return ResponseBuilder.ok();
    }

    @GetMapping("/sets/{criteriaSetId}/items")
    @Operation(summary = "Danh sách dòng chỉ tiêu của một bộ")
    public ResponseEntity<Object> getItems(@PathVariable("criteriaSetId") Long criteriaSetId) {
        return ResponseBuilder.ok(qualityCriteriaService.getItems(criteriaSetId));
    }

    @PutMapping("/sets/{criteriaSetId}/items")
    @Operation(summary = "Ghi đè toàn bộ danh sách dòng chỉ tiêu của một bộ")
    public ResponseEntity<Object> saveItems(
            @PathVariable("criteriaSetId") Long criteriaSetId,
            @RequestBody List<QualityCriteriaItemDto> items) {
        return ResponseBuilder.ok(qualityCriteriaService.saveItems(criteriaSetId, items));
    }

    @PostMapping("/sets/export")
    @Operation(summary = "Xuất danh sách bộ chỉ tiêu ra Excel (theo đúng điều kiện lọc, không phân trang)")
    public ResponseEntity<byte[]> exportSets(
            @RequestBody SearchRequest<QualityCriteriaSetFilterRequest> request) {
        boolean warehouseScope = request != null && request.getFilter() != null
                && isWarehouseGroup(request.getFilter().getCriteriaGroup());
        return excelResponse(qualityCriteriaService.exportSets(request),
                warehouseScope ? "danh_muc_chi_tieu_kho.xlsx" : "danh_muc_chi_tieu_chat_luong.xlsx");
    }

    @GetMapping("/sets/import-template")
    @Operation(summary = "Tải file Excel mẫu để nhập bộ chỉ tiêu (criteriaGroup=KHO: mẫu của màn Chỉ tiêu kho)")
    public ResponseEntity<byte[]> importTemplate(
            @RequestParam(value = "criteriaGroup", required = false) String criteriaGroup) {
        return excelResponse(qualityCriteriaService.importTemplate(criteriaGroup),
                isWarehouseGroup(criteriaGroup) ? "chi_tieu_kho_mau.xlsx" : "chi_tieu_chat_luong_mau.xlsx");
    }

    @PostMapping(value = "/sets/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập bộ chỉ tiêu từ file .xlsx / .xls / .csv vào nhóm của màn gọi — ghi đè theo mã bộ chỉ tiêu")
    public ResponseEntity<Object> importSets(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "criteriaGroup", required = false) String criteriaGroup) {
        return ResponseBuilder.ok(qualityCriteriaService.importSets(file, criteriaGroup));
    }

    /** Chỉ để chọn tên file tải về — nghiệp vụ nhóm do service quyết. */
    private static boolean isWarehouseGroup(String criteriaGroup) {
        return criteriaGroup != null && "KHO".equalsIgnoreCase(criteriaGroup.trim());
    }

    /**
     * Đóng gói mảng byte thành file tải về.
     *
     * <p>Đặt {@code Content-Disposition} kèm tên file để trình duyệt lưu đúng tên; thiếu header này
     * thì file tải về mang tên endpoint ({@code export}) và không có đuôi .xlsx.</p>
     */
    private ResponseEntity<byte[]> excelResponse(byte[] content, String fileName) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(content);
    }
}
