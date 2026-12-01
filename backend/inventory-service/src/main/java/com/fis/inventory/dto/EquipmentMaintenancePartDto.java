package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một dòng "Bộ phận thiết bị" của hồ sơ bảo hành (EQUIPMENT_MAINTENANCE_PART) — chỉ dùng khi Kiểu quản lý serial = 3.
 * Gửi lên: dòng bỏ trống cả tên lẫn serial được bỏ qua; {@code id}/{@code rowNo} do service đặt lại.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class EquipmentMaintenancePartDto {

    private Long id;
    /** STT dòng (1..n) — CHỈ ĐỌC, service đánh lại theo thứ tự dòng gửi lên. */
    private Integer rowNo;
    /** Tên bộ phận — tùy chọn, tối đa 100 ký tự. */
    private String partName;
    /** Số serial bộ phận — bắt buộc với dòng có nhập, không trùng trong hồ sơ (không phân biệt hoa thường). */
    private String partSerialNo;
}
