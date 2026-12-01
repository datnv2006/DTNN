package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Filter request cho tìm kiếm danh mục thuộc tính hàng hóa/VTTB.
 *
 * @author system
 * @since 2026-09-03
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class GoodsAttributeFilterRequest {

    private String code;
    private String name;
    private String dataType;
    private Long goodsCategoryId;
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
