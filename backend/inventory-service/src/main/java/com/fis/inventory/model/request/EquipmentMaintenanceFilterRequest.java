package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Bộ lọc tìm kiếm Hồ sơ bảo hành / phiếu bảo dưỡng.
 *
 * <p>
 * {@code serviceType} do FE ép theo tab đang mở (Bảo hành / Bảo dưỡng / Tra
 * cứu), service
 * không tự đoán. Khoảng ngày {@code fromDate}–{@code toDate} áp vào TRƯỜNG NÀO
 * là do
 * {@code serviceType} quyết định — xem
 * {@code EquipmentMaintenanceSpecification.inDateRange}.
 * </p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class EquipmentMaintenanceFilterRequest {

    /** Ô "Tìm nhanh" — OR số hồ sơ / mã thiết bị / số serial / tên hàng. */
    private String keyword;
    /** WARRANTY | MAINTENANCE. */
    private String serviceType;
    /** Đúng một nút kho (ngăn/lô) đã ghi trên hồ sơ. */
    private Long warehouseId;
    /** Điểm kho — lọc mọi hồ sơ ghi vào bất kỳ nút con nào của điểm kho này. */
    private Long siteId;
    private Long goodsCategoryId;
    /**
     * NOT_STARTED | ACTIVE | NEAR_EXPIRY | EXPIRED — lọc theo ngày hiện tại, xem
     * {@code WarrantyState}.
     */
    private String warrantyState;
    private String approvalStatus;
    private LocalDate fromDate;
    private LocalDate toDate;

    // ----- Các trường lọc mở rộng cho tab Tra cứu thông tin bảo hành -----
    private String equipmentCode;
    private String equipmentName;
    private Long equipmentTypeId;
    private Long buildingId;
    private String partnerOrg;
    private String serialNo;
    private String warrantyType;
    private LocalDate importDateFrom;
    private LocalDate importDateTo;
    private LocalDate warrantyStartDateFrom;
    private LocalDate warrantyStartDateTo;
    private LocalDate warrantyEndDateFrom;
    private LocalDate warrantyEndDateTo;
}
