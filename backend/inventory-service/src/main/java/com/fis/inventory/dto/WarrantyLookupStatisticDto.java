package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO chứa 5 chỉ số thống kê bảo hành cho tab "Tra cứu thông tin BH" (thẻ KPI).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WarrantyLookupStatisticDto {

    /** Tổng số thiết bị quản lý bảo hành. */
    private Long totalEquipment;

    /** Thiết bị đang trong thời gian bảo hành hợp lệ. */
    private Long activeWarranty;

    /** Thiết bị chưa đến ngày bắt đầu bảo hành. */
    private Long notStartedWarranty;

    /** Thiết bị sắp hết hạn bảo hành (trong vòng 60 ngày). */
    private Long nearExpiryWarranty;

    /** Thiết bị đã quá hạn bảo hành. */
    private Long expiredWarranty;
}
