package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Thời hạn bảo hành của một mặt hàng tại một vị trí kho, đọc từ tồn kho chi tiết ({@code STOCK_INVENTORY_DETAIL}
 * WARRANTY_START_DATE / WARRANTY_END_DATE) — ô "Thời hạn bảo hành (Tháng)", "Ngày bắt đầu BH" tự điền ở tab Bảo hành
 * (bao-hanh-vt-tb.md dòng 86-87; nguồn anh Hà chốt 23/10: lấy từ STOCK_INVENTORY_DETAIL, lưu vẫn vào EQUIPMENT_MAINTENANCE).
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class WarrantyStockInfoDto {

    private LocalDate warrantyStartDate;
    private LocalDate warrantyEndDate;
    /** Số tháng tròn giữa ngày bắt đầu và ngày hết hạn. */
    private Integer warrantyMonths;
    /** Số serial của dòng tồn được lấy (trống với hàng quản theo lô). */
    private String serialNo;
}
