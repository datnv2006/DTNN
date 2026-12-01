package com.fis.inventory.controller;

import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.dto.QualityMonthlyResultDto;
import com.fis.inventory.model.request.QualityMonthlyResultFilterRequest;
import com.fis.inventory.service.QualityMonthlyResultService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * API màn "Import báo cáo chất lượng theo tháng" (QUALITY_MONTHLY_RESULT) của phân hệ Quản lý chất lượng hàng.
 *
 * <p>Khác các màn danh sách khác: bảng của một kỳ KHÔNG phân trang (md: chân bảng "N Ngăn/lô") nên {@code /search} nhận
 * thẳng bộ lọc, không bọc {@code SearchRequest}; và không có {@code /create} vì dữ liệu chỉ vào bằng
 * {@code /import}.</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/quality-monthly-result")
@Tag(name = "QualityMonthlyResultController", description = "Import báo cáo chất lượng theo tháng")
public class QualityMonthlyResultController {

    private final QualityMonthlyResultService service;

    @GetMapping("/meta")
    @Operation(summary = "Khai báo mẫu (cột, tiêu đề nhiều tầng) + mã Kết luận — FE vẽ bảng và popup từ đây")
    public ResponseEntity<Object> getMeta() {
        return ResponseBuilder.ok(service.getMeta());
    }

    @GetMapping("/tree")
    @Operation(summary = "Cây Loại hàng (có Bộ/ngành quản lý BTC) › Tên hàng đã có mẫu import")
    public ResponseEntity<Object> getTree() {
        return ResponseBuilder.ok(service.getTree());
    }

    @GetMapping("/periods")
    @Operation(summary = "Các Năm có dữ liệu của tên hàng (gộp năm hiện tại) và kỳ mới nhất có dữ liệu")
    public ResponseEntity<Object> getPeriods(@RequestParam("goodsId") Long goodsId) {
        return ResponseBuilder.ok(service.getPeriods(goodsId));
    }

    @GetMapping("/filter-options")
    @Operation(summary = "Giá trị có trong dữ liệu của tên hàng — nguồn Lọc nâng cao (Chi cục, Điểm kho, Tên hàng)")
    public ResponseEntity<Object> getFilterOptions(@RequestParam("goodsId") Long goodsId) {
        return ResponseBuilder.ok(service.getFilterOptions(goodsId));
    }

    @PostMapping("/search")
    @Operation(summary = "Bảng dữ liệu của một kỳ (không phân trang), kèm ô tìm nhanh + Lọc nâng cao")
    public ResponseEntity<Object> search(@RequestBody QualityMonthlyResultFilterRequest filter) {
        return ResponseBuilder.ok(service.search(filter));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết một dòng (Ngăn/lô × kỳ)")
    public ResponseEntity<Object> getById(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(service.getById(id));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật vị trí lưu kho, giá trị cột nhập, thời điểm kiểm tra, ghi chú của một dòng")
    public ResponseEntity<Object> update(@RequestBody QualityMonthlyResultDto dto) {
        return ResponseBuilder.ok(service.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa cứng một dòng (kèm giá trị cột nhập)")
    public ResponseEntity<Object> delete(@PathVariable("id") Long id) {
        service.delete(id);
        return ResponseBuilder.ok();
    }

    @GetMapping("/locations")
    @Operation(summary = "Cây Chi cục › Điểm kho › Nhà kho › Ngăn › Lô đang chứa hàng của mẫu — nguồn ô Đơn vị/vị trí lưu kho")
    public ResponseEntity<Object> getLocations(
            @RequestParam("goodsId") Long goodsId,
            @RequestParam(value = "includeWarehouseId", required = false) Long includeWarehouseId) {
        return ResponseBuilder.ok(service.getLocations(goodsId, includeWarehouseId));
    }

    @GetMapping("/import-template")
    @Operation(summary = "Tải file Excel mẫu của tên hàng (sheet nhập + DM kho + DM chỉ tiêu chất lượng + DM kết luận)")
    public ResponseEntity<byte[]> importTemplate(@RequestParam("goodsId") Long goodsId) {
        return excelResponse(service.importTemplate(goodsId), service.importTemplateFileName(goodsId));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Nhập từ file .xlsx/.xls cho một kỳ — nhập tất cả hoặc không, dòng lỗi báo kèm lý do + file kết quả")
    public ResponseEntity<Object> importFile(@RequestPart("file") MultipartFile file,
                                             @RequestParam("goodsId") Long goodsId,
                                             @RequestParam("periodMonth") Integer periodMonth,
                                             @RequestParam("periodYear") Integer periodYear) {
        return ResponseBuilder.ok(service.importFile(file, goodsId, periodMonth, periodYear));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách của kỳ đang xem ra Excel (theo đúng điều kiện lọc)")
    public ResponseEntity<byte[]> export(@RequestBody QualityMonthlyResultFilterRequest filter) {
        return excelResponse(service.exportList(filter), service.exportFileName(filter));
    }

    /**
     * Đóng gói mảng byte thành file tải về. Thiếu {@code Content-Disposition} thì trình duyệt lưu file với tên endpoint và
     * không có đuôi .xlsx.
     */
    private ResponseEntity<byte[]> excelResponse(byte[] content, String fileName) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(content);
    }
}
