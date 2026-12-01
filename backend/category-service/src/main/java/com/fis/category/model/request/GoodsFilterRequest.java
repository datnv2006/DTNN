package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Bộ lọc tìm kiếm Danh mục hàng hóa.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class GoodsFilterRequest {

    private String goodsCode;
    private String goodsName;
    private String goodsClass;
    /**
     * Loai hang cha -> GOODS_CATEGORY.GOODS_CATEGORY_ID (them 2026-09-13).
     *
     * <p>Truoc do chi loc duoc bang goodsClass (TEN loai hang, suy tu @Formula). Man "Chi tieu chat
     * luong" can lay cap (id, ten) cua mat hang theo loai hang da chon nen phai loc bang KHOA.</p>
     */
    private Long goodsCategoryId;
    private Integer status;
}
