package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Bộ lọc tìm kiếm Danh mục loại hàng hóa.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class GoodsCategoryFilterRequest {

    private String categoryCode;
    private String categoryName;
    private String goodsClassName;
    private String ministryCode;
    /** Mã Mục đích (AP_DOMAIN PURPOSE), khớp chính xác. */
    private String purpose;
    private Integer status;
    private String keyword;

    public String getCategoryName() {
        return categoryName != null && !categoryName.isBlank() ? categoryName : goodsClassName;
    }

    public String getGoodsClassName() {
        return goodsClassName != null && !goodsClassName.isBlank() ? goodsClassName : categoryName;
    }
}