package com.fis.inventory.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Hàng thực đang nằm trong các Lô kho — chỉ đọc {@code STOCK_INVENTORY} (bảng tồn mà phiếu nhập kho ghi sổ; cùng nguồn màn
 * Tra cứu hàng tồn kho). Native SQL nên đi qua StatementInspector phân quyền dữ liệu như các tra cứu khác.
 */
@Repository
@RequiredArgsConstructor
public class StockLotGoodsRepository {

    /** Gộp theo mặt hàng qua mọi lô đã chọn; chỉ hàng còn tồn; nhiều nhất trước. */
    private static final String GOODS_IN_LOTS = """
            SELECT g.GOODS_ID, g.GOODS_NAME, SUM(si.TOTAL_QTY) AS QTY
              FROM STOCK_INVENTORY si
              JOIN GOODS g ON g.GOODS_ID = si.GOODS_ID
             WHERE si.WAREHOUSE_ID IN (:warehouseIds)
               AND si.TOTAL_QTY > 0
             GROUP BY g.GOODS_ID, g.GOODS_NAME
             ORDER BY SUM(si.TOTAL_QTY) DESC, g.GOODS_NAME, g.GOODS_ID
            """;

    private final EntityManager entityManager;

    /** Cột: [0 goodsId, 1 goodsName, 2 qty]; rỗng nếu lô không có hàng (hoặc ngoài phạm vi dữ liệu của người dùng). */
    @SuppressWarnings("unchecked")
    public List<Object[]> goodsInLots(Collection<Long> warehouseIds) {
        return entityManager.createNativeQuery(GOODS_IN_LOTS).setParameter("warehouseIds", warehouseIds).getResultList();
    }
}
