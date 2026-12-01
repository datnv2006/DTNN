package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Một lựa chọn danh mục Bộ/Ngành; {@code label} dạng "Mã — Tên". */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinistryOptionDto {
    private Long id;
    private String code;
    private String name;
    private String label;
    /** Đơn vị tính — chỉ có ở tên hàng. */
    private String uom;
}
