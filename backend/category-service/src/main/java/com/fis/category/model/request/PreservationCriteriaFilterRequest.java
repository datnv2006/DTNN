package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Filter request cho tìm kiếm danh mục chỉ tiêu sổ bảo quản.
 *
 * @author system
 * @since 2026-09-08
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PreservationCriteriaFilterRequest {

    private String code;
    private String name;
    private Long goodsCategoryId;
    private Long goodsId;
    private String goodsClassName;
    private String goodsName;
    private String dataType;
    private String checkType;
    private String indicatorType;
    private Integer status;
    private String keyword;
    private String quickSearch;

    public String getEffectiveKeyword() {
        if (quickSearch != null && !quickSearch.trim().isEmpty()) {
            return quickSearch.trim();
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            return keyword.trim();
        }
        return null;
    }
}
