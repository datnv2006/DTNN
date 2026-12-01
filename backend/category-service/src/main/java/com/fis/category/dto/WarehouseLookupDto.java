package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một dòng của danh sách chọn kho ({@code GET /warehouse/lookup}), khớp điểm kết nối
 * {@code API_WAREHOUSE_LOOKUP} (VALUE_FIELD = id, LABEL_FIELD = name).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WarehouseLookupDto {
    private Long id;
    private String code;
    private String name;
    /** Cấp kho: DEPT / BRANCH / SITE / BUILDING / COMPARTMENT / LOT. */
    private String whLevel;
}
