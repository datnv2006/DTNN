package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Cây Loại hàng / Tên hàng (cột trái màn "Quản lý chứng thư") kèm số lượng chứng thư của từng nút.
 *
 * <p>Nguồn: Danh mục loại hàng hóa ({@code GOODS_CATEGORY}) > Danh mục hàng DTQG ({@code GOODS}, con của loại), chỉ
 * bản ghi Hiệu lực; số đếm lấy từ {@code DOC_REGISTER}. Loại chưa có tên hàng nào thì {@link CategoryNode#getGoods()}
 * rỗng — FE hiện "Chưa có tên hàng".</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocRegisterTreeDto {

    /** Số lượng TOÀN BỘ chứng thư — nút "Tất cả chứng thư". */
    private long total;
    private List<CategoryNode> categories;

    /** Nút Loại hàng. */
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Builder
    public static class CategoryNode {
        private Long id;
        private String code;
        private String name;
        /** Số chứng thư của loại hàng này (gồm cả chứng thư chưa gán Tên hàng nào trong cây). */
        private long count;
        private List<GoodsNode> goods;
    }

    /** Nút Tên hàng hóa. */
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Builder
    public static class GoodsNode {
        private Long id;
        private String code;
        private String name;
        private long count;
    }
}
