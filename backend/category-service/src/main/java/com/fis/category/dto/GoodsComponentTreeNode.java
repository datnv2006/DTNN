package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Nút cây hàng hóa vật tư của màn Bộ phận/Phụ kiện.
 * nodeType = CATEGORY (loại hàng nhóm VT, id = GOODS_CATEGORY_ID) hoặc GOODS (id = GOODS_ID).
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class GoodsComponentTreeNode {

    public static final String CATEGORY = "CATEGORY";
    public static final String GOODS = "GOODS";

    private Long id;
    private String nodeType;
    private String code;
    private String name;
    /** Số bộ phận/phụ kiện của tab hiện tại thuộc nút, tính cả nút con (mọi trạng thái). 0 = FE không hiện số. */
    private long count;
    @Builder.Default
    private List<GoodsComponentTreeNode> children = new ArrayList<>();
}
