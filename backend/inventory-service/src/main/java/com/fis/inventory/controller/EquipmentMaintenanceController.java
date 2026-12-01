package com.fis.inventory.controller;

import com.fis.inventory.dto.EquipmentMaintenanceDto;
import com.fis.inventory.model.request.EquipmentMaintenanceFilterRequest;
import com.fis.inventory.model.request.EquipmentMaintenanceReasonRequest;
import com.fis.inventory.service.EquipmentMaintenanceService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * API màn "Quản lý bảo hành bảo dưỡng" của phân hệ Quản lý chất lượng hàng.
 *
 * <p>
 * 3 tab của màn (Bảo hành · Bảo dưỡng · Tra cứu thông tin BH) dùng CHUNG bộ
 * endpoint này,
 * phân biệt bằng {@code serviceType} trong filter.
 * </p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/equipment-maintenance")
@Tag(name = "EquipmentMaintenanceController", description = "Quản lý bảo hành, bảo dưỡng vật tư - thiết bị")
public class EquipmentMaintenanceController {

    private final EquipmentMaintenanceService equipmentMaintenanceService;

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm hồ sơ bảo hành / phiếu bảo dưỡng có phân trang")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<EquipmentMaintenanceFilterRequest> request) {
        return ResponseBuilder.ok(equipmentMaintenanceService.search(request));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách hồ sơ bảo hành ra Excel (theo điều kiện lọc, không phân trang)")
    public ResponseEntity<byte[]> export(@RequestBody SearchRequest<EquipmentMaintenanceFilterRequest> request) {
        // Content-Disposition kèm tên file — thiếu thì trình duyệt lưu với tên
        // "export", không đuôi .xlsx.
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"danh_sach_bao_hanh_vttb.xlsx\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(equipmentMaintenanceService.exportWarranty(request));
    }

    @PostMapping("/maintenance/export")
    @Operation(summary = "Xuất danh sách phiếu bảo dưỡng ra Excel (theo điều kiện lọc, không phân trang)")
    public ResponseEntity<byte[]> exportMaintenance(
            @RequestBody SearchRequest<EquipmentMaintenanceFilterRequest> request) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Danh-sach-bao-duong-vat-tu-thiet-bi.xlsx\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(equipmentMaintenanceService.exportMaintenance(request));
    }

    @PostMapping("/warranty-lookup/export")
    @Operation(summary = "Xuất danh sách tra cứu thông tin bảo hành ra Excel (17 cột theo đặc tả tra cứu, không phân trang)")
    public ResponseEntity<byte[]> exportWarrantyLookup(
            @RequestBody SearchRequest<EquipmentMaintenanceFilterRequest> request) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"tra_cuu_thong_tin_bao_hanh.xlsx\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(equipmentMaintenanceService.exportWarrantyLookup(request));
    }

    @GetMapping("/warranty-logs")
    @Operation(summary = "Nhật ký bảo hành — các hồ sơ bảo hành cùng loại vật tư thiết bị")
    public ResponseEntity<Object> getWarrantyLogs(
            @RequestParam("goodsCategoryId") Long goodsCategoryId,
            @RequestParam(value = "excludeId", required = false) Long excludeId) {
        return ResponseBuilder.ok(equipmentMaintenanceService.getWarrantyLogs(goodsCategoryId, excludeId));
    }

    @GetMapping("/warranty-statistics")
    @Operation(summary = "Thống kê bảo hành cho tab Tra cứu thông tin BH (5 chỉ số KPI toàn cục)")
    public ResponseEntity<Object> getWarrantyStatistics() {
        return ResponseBuilder.ok(equipmentMaintenanceService.getWarrantyStatistics());
    }

    @PostMapping("/warranty-tab-counts")
    @Operation(summary = "Đếm số lượng theo từng tab trạng thái bảo hành trên tập đã lọc")
    public ResponseEntity<Object> countWarrantyTabs(
            @RequestBody SearchRequest<EquipmentMaintenanceFilterRequest> request) {
        return ResponseBuilder.ok(equipmentMaintenanceService.countWarrantyTabs(request));
    }

    @GetMapping("/distinct-providers")
    @Operation(summary = "Danh sách đơn vị bảo hành / nhà cung cấp distinct dùng cho combobox lọc")
    public ResponseEntity<Object> getDistinctProviders(
            @RequestParam(value = "serviceType", required = false, defaultValue = "WARRANTY") String serviceType) {
        return ResponseBuilder.ok(equipmentMaintenanceService.getDistinctProviders(serviceType));
    }

    @GetMapping("/warranty-contracts")
    @Operation(summary = "Hợp đồng kèm dòng hàng + Bên B cho ô Số hợp đồng màn Bảo hành")
    public ResponseEntity<Object> getWarrantyContracts(
            @RequestParam(value = "keyword", required = false) String keyword) {
        return ResponseBuilder.ok(equipmentMaintenanceService.getWarrantyContracts(keyword));
    }

    @GetMapping("/warranty-stock")
    @Operation(summary = "Thời hạn bảo hành theo tồn kho (STOCK_INVENTORY_DETAIL) của mặt hàng — tự điền tab Bảo hành",
            description = "Theo Tên hàng (goodsId, bắt buộc). serialNo, warehouseId (nút sâu nhất đã chọn) tùy chọn: khớp thì "
                    + "ưu tiên dòng serial đó / dòng tồn ở đúng vị trí đó. Không có dữ liệu → data null.")
    public ResponseEntity<Object> getStockWarranty(@RequestParam(value = "warehouseId", required = false) Long warehouseId,
                                                   @RequestParam("goodsId") Long goodsId,
                                                   @RequestParam(value = "serialNo", required = false) String serialNo) {
        return ResponseBuilder.ok(equipmentMaintenanceService.getStockWarranty(warehouseId, goodsId, serialNo));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết hồ sơ bảo hành / phiếu bảo dưỡng")
    public ResponseEntity<Object> getById(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(equipmentMaintenanceService.getById(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới hồ sơ bảo hành / phiếu bảo dưỡng (luôn ở Dự thảo)")
    public ResponseEntity<Object> create(@RequestBody EquipmentMaintenanceDto dto) {
        return ResponseBuilder.ok(equipmentMaintenanceService.create(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật hồ sơ bảo hành / phiếu bảo dưỡng (chỉ Dự thảo)")
    public ResponseEntity<Object> update(@RequestBody EquipmentMaintenanceDto dto) {
        return ResponseBuilder.ok(equipmentMaintenanceService.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa hồ sơ bảo hành / phiếu bảo dưỡng (chỉ Dự thảo)")
    public ResponseEntity<Object> delete(@PathVariable("id") Long id) {
        equipmentMaintenanceService.delete(id);
        return ResponseBuilder.ok();
    }

    @PutMapping("/{id}/submit")
    @Operation(summary = "Gửi duyệt (DuThao -> ChoDuyet)")
    public ResponseEntity<Object> submit(
            @PathVariable("id") Long id,
            @RequestBody(required = false) EquipmentMaintenanceDto dto) {
        return ResponseBuilder.ok(equipmentMaintenanceService.submit(id, dto));
    }

    @PutMapping("/{id}/approve")
    @Operation(summary = "Phê duyệt (ChoDuyet -> DaDuyet)")
    public ResponseEntity<Object> approve(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(equipmentMaintenanceService.approve(id));
    }

    @PutMapping("/{id}/reject")
    @Operation(summary = "Từ chối (ChoDuyet -> TuChoi), bắt buộc có lý do")
    public ResponseEntity<Object> reject(
            @PathVariable("id") Long id,
            @RequestBody(required = false) EquipmentMaintenanceReasonRequest request) {
        return ResponseBuilder.ok(
                equipmentMaintenanceService.reject(id, request == null ? null : request.getReason()));
    }

    @PutMapping("/{id}/cancel")
    @Operation(summary = "Hủy văn bản (ChoDuyet -> DaHuy), bắt buộc có lý do")
    public ResponseEntity<Object> cancel(
            @PathVariable("id") Long id,
            @RequestBody(required = false) EquipmentMaintenanceReasonRequest request) {
        return ResponseBuilder.ok(
                equipmentMaintenanceService.cancel(id, request == null ? null : request.getReason()));
    }

    @GetMapping("/{id}/service-logs")
    @Operation(summary = "Lịch sử bảo hành / sửa chữa của thiết bị (các bản ghi cùng số serial)")
    public ResponseEntity<Object> getServiceLogs(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(equipmentMaintenanceService.getServiceLogs(id));
    }
}
