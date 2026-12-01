package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một Bộ/ngành trên combobox "Bộ/ngành quản lý" của Danh mục kho ({@code GET /warehouse/ministries}).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WarehouseMinistryDto {
    /** Mã Bộ/ngành = {@code AP_DOMAIN.CODE} loại MINISTRY (BTC, BCA…). */
    private String code;
    private String name;
}
