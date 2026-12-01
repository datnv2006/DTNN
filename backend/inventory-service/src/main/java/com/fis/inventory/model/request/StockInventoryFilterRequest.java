package com.fis.inventory.model.request;

import lombok.Data;

import java.util.List;

/**
 * Điều kiện màn Tra cứu hàng tồn kho (tra-cuu-hang-ton-kho.md §2) — 3 chiều lọc giao nhau (BR9).
 */
@Data
public class StockInventoryFilterRequest {
    /** Ô Tìm kiếm nhanh — đối chiếu trên mọi cột đang hiển thị. */
    private String keyword;
    /** Nhánh đang chọn ở cây Danh mục kho — lấy cả nhánh con. */
    private Long warehouseId;
    /** Các node hàng đã tick ở bộ lọc nâng cao; rỗng = lấy toàn bộ (BR7). */
    private List<Long> goodsIds;
}
