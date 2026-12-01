package com.fis.inventory.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * Đọc tồn kho + phiếu xuất cho màn "Import báo cáo chất lượng theo tháng" — CHỈ ĐỌC {@code STOCK_INVENTORY},
 * {@code STOCK_MOVEMENT}, {@code DOC_HEADER}. Native SQL nên đi qua StatementInspector phân quyền dữ liệu như các tra cứu
 * kho khác (không bỏ phạm vi của người dùng).
 */
@Repository
@RequiredArgsConstructor
public class QualityMonthlyStockRepository {

    /** Ngăn/lô đang chứa hàng: còn tồn của ít nhất một mặt hàng trong tập "hàng của mẫu". */
    private static final String WAREHOUSES_WITH_GOODS = """
            SELECT DISTINCT si.WAREHOUSE_ID
              FROM STOCK_INVENTORY si
             WHERE si.GOODS_ID IN (:goodsIds)
               AND si.TOTAL_QTY > 0
            """;

    /** Mọi cặp (kho, tên hàng) còn tồn — cột "Tên hàng đang bảo quản" của sheet DM kho trong file mẫu. */
    private static final String STORED_GOODS = """
            SELECT DISTINCT si.WAREHOUSE_ID, g.GOODS_NAME
              FROM STOCK_INVENTORY si
              JOIN GOODS g ON g.GOODS_ID = si.GOODS_ID
             WHERE si.TOTAL_QTY > 0
             ORDER BY si.WAREHOUSE_ID, g.GOODS_NAME
            """;

    /**
     * Phiếu xuất kho ĐÃ DUYỆT của các Ngăn/lô trong khoảng ngày: cùng điều kiện "biến động xuất hiệu lực" và cùng ngày
     * nghiệp vụ ({@code MOVEMENT_DATE}, dòng cũ lùi về thời điểm duyệt) với {@code StockMovementLookupRepository}.
     * {@code TOTAL_QTY} của dòng xuất âm nên lấy {@code ABS}; số lượng theo đơn vị tính của hàng ({@code GOODS.UOM}).
     */
    private static final String EXPORTS = """
            SELECT sm.WAREHOUSE_ID,
                   COALESCE(CAST(sm.MOVEMENT_DATE AS TIMESTAMP), sm.APPROVED_AT) AS MOVE_AT,
                   ABS(sm.TOTAL_QTY) AS QTY,
                   g.UOM
              FROM STOCK_MOVEMENT sm
              JOIN DOC_HEADER v ON v.DOC_HEADER_ID = sm.VOUCHER_ID
              JOIN GOODS g ON g.GOODS_ID = sm.GOODS_ID
             WHERE sm.MOVEMENT_TYPE = 'EXPORT'
               AND sm.MOVEMENT_STATUS = 'APPROVED'
               AND sm.APPROVED_AT IS NOT NULL
               AND v.DIRECTION = 'EXPORT'
               AND v.APPROVAL_STATUS = 'DaDuyet'
               AND COALESCE(v.STATUS, 1) = 1
               AND sm.GOODS_ID IN (:goodsIds)
               AND sm.WAREHOUSE_ID IN (:warehouseIds)
               AND COALESCE(CAST(sm.MOVEMENT_DATE AS TIMESTAMP), sm.APPROVED_AT) >= :fromAt
               AND COALESCE(CAST(sm.MOVEMENT_DATE AS TIMESTAMP), sm.APPROVED_AT) < :toAt
             ORDER BY MOVE_AT
            """;

    private final EntityManager entityManager;

    /** Id kho (Ngăn/lô) còn tồn của một trong các mặt hàng; rỗng nếu không có hoặc ngoài phạm vi dữ liệu của người dùng. */
    @SuppressWarnings("unchecked")
    public List<Number> warehouseIdsWithGoods(Collection<Long> goodsIds) {
        if (goodsIds == null || goodsIds.isEmpty()) {
            return List.of();
        }
        return entityManager.createNativeQuery(WAREHOUSES_WITH_GOODS).setParameter("goodsIds", goodsIds).getResultList();
    }

    /** Cột: [0 warehouseId, 1 goodsName]. */
    @SuppressWarnings("unchecked")
    public List<Object[]> storedGoods() {
        return entityManager.createNativeQuery(STORED_GOODS).getResultList();
    }

    /**
     * Cột: [0 warehouseId, 1 thời điểm xuất (Timestamp), 2 số lượng (theo ĐVT của hàng), 3 mã ĐVT]. Khoảng ngày
     * {@code [from, to]} gồm cả hai đầu.
     */
    @SuppressWarnings("unchecked")
    public List<Object[]> exports(Collection<Long> goodsIds, Collection<Long> warehouseIds, LocalDate from, LocalDate to) {
        if (goodsIds == null || goodsIds.isEmpty() || warehouseIds == null || warehouseIds.isEmpty()) {
            return List.of();
        }
        return entityManager.createNativeQuery(EXPORTS)
                .setParameter("goodsIds", goodsIds)
                .setParameter("warehouseIds", warehouseIds)
                .setParameter("fromAt", from.atStartOfDay())
                .setParameter("toAt", to.plusDays(1).atStartOfDay())
                .getResultList();
    }
}
