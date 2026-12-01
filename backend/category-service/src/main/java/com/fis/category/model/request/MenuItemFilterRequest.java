package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Điều kiện tìm kiếm mục menu.
 *
 * @author system
 * @since 2026-09-24
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MenuItemFilterRequest {

    /** Tìm kiếm nhanh theo mã hoặc nhãn menu. */
    private String keyword;

    private String code;
    private String label;
    private String moduleCode;
    private String parentCode;
    private Integer status;
    private Boolean rootOnly;
}
