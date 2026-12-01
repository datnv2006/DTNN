package com.fis.inventory.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.inventory.entity.StockLedger;
import com.fis.inventory.model.repo.StockQtySum;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * Repository dòng sổ/thẻ kho (STOCK_LEDGER).
 */
@Repository
public interface StockLedgerRepository extends BaseRepository<StockLedger, Long> {

    List<StockLedger> findByStockCardIdOrderByLedgerIdAsc(Long stockCardId);

    List<StockLedger> findByStockCardIdInOrderByLedgerIdAsc(Collection<Long> stockCardIds);

    void deleteByStockCardId(Long stockCardId);

    /**
     * Xóa dòng của nhiều thẻ bằng MỘT câu DELETE. Method derive {@code deleteBy…In} của Spring Data tải từng
     * entity về rồi xóa từng dòng một, nên viết tay @Query; chỉ dùng khi xóa thẻ (không cần callback entity).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM StockLedger l WHERE l.stockCardId IN :stockCardIds")
    void deleteByStockCardIdIn(@Param("stockCardIds") Collection<Long> stockCardIds);

    /**
     * Tồn theo (mặt hàng, đơn giá) = Σ nhập − Σ xuất của các PHIẾU nhập/xuất kho ĐÃ DUYỆT, đọc từ sổ biến động
     * {@code STOCK_MOVEMENT} (config-engine ghi khi duyệt phiếu), thuộc các nút kho {@code warehouseIds}, thời điểm
     * DUYỆT ({@code APPROVED_AT}) ≤ {@code cutoffTime}, hàng thuộc Loại hàng {@code goodsCategoryId} (the-kiem-ke.md
     * §Nguồn dữ liệu: mốc là ngày duyệt của phiếu, không phải ngày nhập/xuất ghi trên phiếu; không lấy từ Thẻ kho).
     *
     * <p>Số lượng + đơn giá lấy ở {@code STOCK_MOVEMENT_DETAIL} ({@code QTY} có dấu: nhập +, xuất −). Đơn giá của phần
     * biến động thiếu (dữ liệu trước 23/10) thì lấy giá lô {@code STOCK_INVENTORY_DETAIL.UNIT_PRICE}; vẫn không có đơn
     * giá thì bỏ qua — không xếp được vào dòng tồn nào. Dòng {@code HOLD}/{@code CANCEL} không tính.</p>
     */
    @Query(nativeQuery = true, value = """
            SELECT m.GOODS_ID, COALESCE(md.UNIT_PRICE, sid.UNIT_PRICE), SUM(md.QTY)
            FROM STOCK_MOVEMENT m
            JOIN STOCK_MOVEMENT_DETAIL md ON md.MOVEMENT_ID = m.MOVEMENT_ID
            LEFT JOIN STOCK_INVENTORY_DETAIL sid ON sid.STOCK_INVENTORY_DETAIL_ID = md.STOCK_INVENTORY_DETAIL_ID
            JOIN GOODS g ON g.GOODS_ID = m.GOODS_ID
            WHERE m.MOVEMENT_STATUS = 'APPROVED'
              AND m.MOVEMENT_TYPE IN ('IMPORT', 'EXPORT')
              AND m.APPROVED_AT <= :cutoffTime
              AND m.WAREHOUSE_ID IN (:warehouseIds)
              AND g.GOODS_CATEGORY_ID = :goodsCategoryId
              AND COALESCE(md.UNIT_PRICE, sid.UNIT_PRICE) IS NOT NULL
            GROUP BY m.GOODS_ID, COALESCE(md.UNIT_PRICE, sid.UNIT_PRICE)
            """)
    List<Object[]> sumApprovedMovementRows(@Param("warehouseIds") Collection<Long> warehouseIds,
                                           @Param("cutoffTime") LocalDateTime cutoffTime,
                                           @Param("goodsCategoryId") Long goodsCategoryId);

    /** {@link #sumApprovedMovementRows} đổi sang {@link StockQtySum} (Oracle trả NUMBER là BigDecimal). */
    default List<StockQtySum> sumApprovedMovementQtyByGoodsAndPrice(Collection<Long> warehouseIds,
                                                                    LocalDateTime cutoffTime, Long goodsCategoryId) {
        return sumApprovedMovementRows(warehouseIds, cutoffTime, goodsCategoryId).stream()
                .map(row -> new StockQtySum(((Number) row[0]).longValue(), (BigDecimal) row[1], (BigDecimal) row[2]))
                .toList();
    }

    /**
     * Mốc vào sổ của từng phiếu nhập/xuất trong {@code voucherIds} ({@code STOCK_MOVEMENT.VOUCHER_ID} = DOC_HEADER_ID):
     * {@code [VOUCHER_ID, MAX(APPROVED_AT), MAX(MOVEMENT_ID)]} của các dòng sổ {@code APPROVED}. Phiếu đã hủy (dòng sổ
     * {@code CANCEL}) hoặc duyệt trước khi có sổ biến động thì không có dòng nào.
     */
    @Query(nativeQuery = true, value = """
            SELECT m.VOUCHER_ID, MAX(m.APPROVED_AT), MAX(m.MOVEMENT_ID)
            FROM STOCK_MOVEMENT m
            WHERE m.VOUCHER_ID IN (:voucherIds)
              AND m.MOVEMENT_STATUS = 'APPROVED'
              AND m.MOVEMENT_TYPE IN ('IMPORT', 'EXPORT')
            GROUP BY m.VOUCHER_ID
            """)
    List<Object[]> approvedMovementMarkRows(@Param("voucherIds") Collection<Long> voucherIds);

    /**
     * Tích lượng kho (m²) GIẢI PHÓNG của từng phiếu xuất trong {@code voucherIds} (the-kho.md, BA chốt vòng 9): mỗi dòng
     * xuất trả lại {@code USED_AREA × SL xuất / SL nhập gốc} của dòng tồn nó trừ — cùng tỷ lệ với "m² còn lại"
     * ({@link #sumUsedAreaByWarehouseRows}). Tích lượng gốc lấy từ dòng biến động NHẬP của dòng tồn (vẫn còn khi xuất
     * serial đã xoá dòng tồn); dòng tồn từ Số dư khởi tạo không có dòng nhập thì lấy {@code USED_AREA / OPENING_QTY}.
     * Phiếu không trừ dòng nào mang tích lượng thì không có trong kết quả. Trả {@code [VOUCHER_ID, Σ tích lượng]}.
     */
    @Query(nativeQuery = true, value = """
            SELECT m.VOUCHER_ID,
                   SUM(ABS(md.QTY) * COALESCE(src.AREA / NULLIF(src.QTY, 0), sid.USED_AREA / NULLIF(sid.OPENING_QTY, 0)))
            FROM STOCK_MOVEMENT m
            JOIN STOCK_MOVEMENT_DETAIL md ON md.MOVEMENT_ID = m.MOVEMENT_ID
            LEFT JOIN (SELECT im.STOCK_INVENTORY_DETAIL_ID, SUM(im.USED_AREA) AREA, SUM(im.QTY) QTY
                         FROM STOCK_MOVEMENT_DETAIL im
                         JOIN STOCK_MOVEMENT i ON i.MOVEMENT_ID = im.MOVEMENT_ID
                        WHERE i.MOVEMENT_TYPE = 'IMPORT' AND i.MOVEMENT_STATUS = 'APPROVED'
                          AND im.USED_AREA IS NOT NULL AND im.QTY > 0
                        GROUP BY im.STOCK_INVENTORY_DETAIL_ID) src
                   ON src.STOCK_INVENTORY_DETAIL_ID = md.STOCK_INVENTORY_DETAIL_ID
            LEFT JOIN STOCK_INVENTORY_DETAIL sid ON sid.STOCK_INVENTORY_DETAIL_ID = md.STOCK_INVENTORY_DETAIL_ID
            WHERE m.VOUCHER_ID IN (:voucherIds)
              AND m.MOVEMENT_TYPE = 'EXPORT'
              AND m.MOVEMENT_STATUS = 'APPROVED'
              AND (src.AREA IS NOT NULL OR sid.USED_AREA IS NOT NULL)
            GROUP BY m.VOUCHER_ID
            """)
    List<Object[]> releasedUsedAreaRows(@Param("voucherIds") Collection<Long> voucherIds);

    /**
     * Tồn lũy kế theo (mặt hàng, đơn giá) TÍNH TỚI một mốc vào sổ — cùng nguồn + cách cộng với
     * {@link #sumApprovedMovementRows} (Thẻ kiểm kê), khác ở chỗ lọc theo mặt hàng và mốc là CẶP
     * ({@code APPROVED_AT}, {@code MOVEMENT_ID}): dòng sổ duyệt trước {@code asOf}, hoặc cùng {@code asOf} mà
     * {@code MOVEMENT_ID ≤ lastMovementId} (hai phiếu duyệt cùng thời điểm vẫn có thứ tự). {@code lastMovementId}
     * = -1 thì chỉ lấy dòng duyệt TRƯỚC {@code asOf}.
     */
    @Query(nativeQuery = true, value = """
            SELECT m.GOODS_ID, COALESCE(md.UNIT_PRICE, sid.UNIT_PRICE), SUM(md.QTY)
            FROM STOCK_MOVEMENT m
            JOIN STOCK_MOVEMENT_DETAIL md ON md.MOVEMENT_ID = m.MOVEMENT_ID
            LEFT JOIN STOCK_INVENTORY_DETAIL sid ON sid.STOCK_INVENTORY_DETAIL_ID = md.STOCK_INVENTORY_DETAIL_ID
            WHERE m.MOVEMENT_STATUS = 'APPROVED'
              AND m.MOVEMENT_TYPE IN ('IMPORT', 'EXPORT')
              AND m.WAREHOUSE_ID IN (:warehouseIds)
              AND m.GOODS_ID IN (:goodsIds)
              AND (m.APPROVED_AT < :asOf OR (m.APPROVED_AT = :asOf AND m.MOVEMENT_ID <= :lastMovementId))
              AND COALESCE(md.UNIT_PRICE, sid.UNIT_PRICE) IS NOT NULL
            GROUP BY m.GOODS_ID, COALESCE(md.UNIT_PRICE, sid.UNIT_PRICE)
            """)
    List<Object[]> sumMovementUntilRows(@Param("warehouseIds") Collection<Long> warehouseIds,
                                        @Param("goodsIds") Collection<Long> goodsIds,
                                        @Param("asOf") LocalDateTime asOf,
                                        @Param("lastMovementId") Long lastMovementId);

    /** {@link #sumMovementUntilRows} đổi sang {@link StockQtySum}. */
    default List<StockQtySum> sumMovementUntil(Collection<Long> warehouseIds, Collection<Long> goodsIds,
                                               LocalDateTime asOf, Long lastMovementId) {
        return sumMovementUntilRows(warehouseIds, goodsIds, asOf, lastMovementId).stream()
                .map(row -> new StockQtySum(((Number) row[0]).longValue(), (BigDecimal) row[1], (BigDecimal) row[2]))
                .toList();
    }

    /**
     * Lịch sử sổ biến động {@code APPROVED} của các nút kho {@code warehouseIds} × mặt hàng {@code goodsIds}, KHÔNG cắt
     * theo mốc — mỗi dòng {@code [WAREHOUSE_ID, GOODS_ID, đơn giá, APPROVED_AT, MOVEMENT_ID, Σ QTY]}. Thẻ kho nạp một lần
     * cho cả trang rồi cộng dồn trong bộ nhớ theo mốc từng thẻ (cùng điều kiện {@link #sumMovementUntilRows}), thay vì mỗi
     * thẻ một truy vấn (N+1).
     */
    @Query(nativeQuery = true, value = """
            SELECT m.WAREHOUSE_ID, m.GOODS_ID, COALESCE(md.UNIT_PRICE, sid.UNIT_PRICE), m.APPROVED_AT, m.MOVEMENT_ID,
                   SUM(md.QTY)
            FROM STOCK_MOVEMENT m
            JOIN STOCK_MOVEMENT_DETAIL md ON md.MOVEMENT_ID = m.MOVEMENT_ID
            LEFT JOIN STOCK_INVENTORY_DETAIL sid ON sid.STOCK_INVENTORY_DETAIL_ID = md.STOCK_INVENTORY_DETAIL_ID
            WHERE m.MOVEMENT_STATUS = 'APPROVED'
              AND m.MOVEMENT_TYPE IN ('IMPORT', 'EXPORT')
              AND m.APPROVED_AT IS NOT NULL
              AND m.WAREHOUSE_ID IN (:warehouseIds)
              AND m.GOODS_ID IN (:goodsIds)
              AND COALESCE(md.UNIT_PRICE, sid.UNIT_PRICE) IS NOT NULL
            GROUP BY m.WAREHOUSE_ID, m.GOODS_ID, COALESCE(md.UNIT_PRICE, sid.UNIT_PRICE), m.APPROVED_AT, m.MOVEMENT_ID
            """)
    List<Object[]> movementHistoryRows(@Param("warehouseIds") Collection<Long> warehouseIds,
                                       @Param("goodsIds") Collection<Long> goodsIds);

    /**
     * Số dư khởi tạo theo ngày — {@code [WAREHOUSE_ID, GOODS_ID, UNIT_PRICE, OPENING_DATE, Σ OPENING_QTY]}, không cắt
     * theo ngày (Thẻ kho tự lọc {@code OPENING_DATE ≤ mốc} trong bộ nhớ, như {@link #sumOpeningQtyForGoodsRows}).
     */
    @Query(nativeQuery = true, value = """
            SELECT i.WAREHOUSE_ID, i.GOODS_ID, d.UNIT_PRICE, d.OPENING_DATE, SUM(d.OPENING_QTY)
            FROM STOCK_INVENTORY_DETAIL d
            JOIN STOCK_INVENTORY i ON i.STOCK_INVENTORY_ID = d.STOCK_INVENTORY_ID
            WHERE d.OPENING_QTY IS NOT NULL
              AND d.UNIT_PRICE IS NOT NULL
              AND d.OPENING_DATE IS NOT NULL
              AND i.WAREHOUSE_ID IN (:warehouseIds)
              AND i.GOODS_ID IN (:goodsIds)
            GROUP BY i.WAREHOUSE_ID, i.GOODS_ID, d.UNIT_PRICE, d.OPENING_DATE
            """)
    List<Object[]> openingHistoryRows(@Param("warehouseIds") Collection<Long> warehouseIds,
                                      @Param("goodsIds") Collection<Long> goodsIds);

    /**
     * Số lượng (nhập +, xuất −) của các phiếu Đã duyệt CHƯA có dòng sổ biến động {@code APPROVED} (duyệt trước khi có
     * sổ biến động) mà thẻ kho còn hiệu lực, đọc từ dòng thẻ — {@code [WAREHOUSE_ID của thẻ, GOODS_ID, UNIT_PRICE,
     * ngày duyệt, DOC_HEADER_ID, Σ QTY]}, không cắt theo mốc (Thẻ kho tự lọc theo (ngày duyệt, id phiếu) trong bộ nhớ).
     * Thẻ Dự thảo / Chờ duyệt / Từ chối đều tính (trình ký thẻ không ảnh hưởng tồn — the-kho.md §Vai trò của thẻ), thẻ
     * Đã hủy thì không; mỗi phiếu chỉ tính MỘT thẻ (thẻ mới nhất còn hiệu lực — phiếu có thẻ Từ chối cũ + thẻ lập lại
     * không bị cộng đôi).
     */
    @Query(nativeQuery = true, value = """
            SELECT c.WAREHOUSE_ID, l.GOODS_ID, l.UNIT_PRICE, COALESCE(h.APPROVED_DATE, TRUNC(SYSDATE)), h.DOC_HEADER_ID,
                   SUM(COALESCE(l.IN_QTY, 0) - COALESCE(l.OUT_QTY, 0))
            FROM STOCK_LEDGER l
            JOIN STOCK_CARD c ON c.STOCK_CARD_ID = l.STOCK_CARD_ID
            JOIN DOC_HEADER h ON h.DIRECTION = c.VOUCHER_DIRECTION AND h.DOC_NO = c.VOUCHER_NO
            WHERE c.CARD_TYPE = 'STOCK_CARD'
              AND c.APPROVAL_STATUS <> :cancelledStatus
              AND c.STOCK_CARD_ID = (SELECT MAX(c2.STOCK_CARD_ID) FROM STOCK_CARD c2
                                     WHERE c2.CARD_TYPE = 'STOCK_CARD'
                                       AND c2.VOUCHER_DIRECTION = c.VOUCHER_DIRECTION
                                       AND c2.VOUCHER_NO = c.VOUCHER_NO
                                       AND c2.APPROVAL_STATUS <> :cancelledStatus)
              AND h.APPROVAL_STATUS = :approvedStatus
              AND NOT EXISTS (SELECT 1 FROM STOCK_MOVEMENT m
                              WHERE m.VOUCHER_ID = h.DOC_HEADER_ID AND m.MOVEMENT_STATUS = 'APPROVED')
              AND c.WAREHOUSE_ID IN (:warehouseIds)
              AND l.GOODS_ID IN (:goodsIds)
              AND l.UNIT_PRICE IS NOT NULL
            GROUP BY c.WAREHOUSE_ID, l.GOODS_ID, l.UNIT_PRICE, COALESCE(h.APPROVED_DATE, TRUNC(SYSDATE)), h.DOC_HEADER_ID
            """)
    List<Object[]> unmarkedCardHistoryRows(@Param("warehouseIds") Collection<Long> warehouseIds,
                                           @Param("goodsIds") Collection<Long> goodsIds,
                                           @Param("approvedStatus") String approvedStatus,
                                           @Param("cancelledStatus") String cancelledStatus);

    /**
     * Kiểm kê cuối kỳ của Thẻ kho (the-kho.md §Xem văn bản, BA chốt vòng 8-9): Số lượng tồn thực tế kiểm kê của
     * Thẻ kiểm kê ({@code CARD_TYPE='COUNT_CARD'}) Đã duyệt GẦN NHẤT có thời điểm kiểm kê trong
     * [{@code fromTime}, {@code untilTime}), đúng nút kho + mặt hàng + đơn giá (dòng không ghi đơn giá thì lấy đơn giá
     * đầu thẻ — như {@code StockCardServiceImpl}). Rỗng = không có thẻ kiểm kê nào.
     */
    @Query(nativeQuery = true, value = """
            SELECT l.ACTUAL_QTY
            FROM STOCK_LEDGER l
            JOIN STOCK_CARD c ON c.STOCK_CARD_ID = l.STOCK_CARD_ID
            WHERE c.CARD_TYPE = 'COUNT_CARD'
              AND c.APPROVAL_STATUS = :approvedStatus
              AND c.WAREHOUSE_ID = :warehouseId
              AND l.GOODS_ID = :goodsId
              AND COALESCE(l.UNIT_PRICE, c.UNIT_PRICE) = :unitPrice
              AND l.ACTUAL_QTY IS NOT NULL
              AND c.CUTOFF_TIME >= :fromTime
              AND c.CUTOFF_TIME < :untilTime
            ORDER BY c.CUTOFF_TIME DESC, c.STOCK_CARD_ID DESC
            FETCH FIRST 1 ROWS ONLY
            """)
    List<BigDecimal> latestApprovedCountQty(@Param("warehouseId") Long warehouseId,
                                            @Param("goodsId") Long goodsId,
                                            @Param("unitPrice") BigDecimal unitPrice,
                                            @Param("fromTime") LocalDateTime fromTime,
                                            @Param("untilTime") LocalDateTime untilTime,
                                            @Param("approvedStatus") String approvedStatus);

    /**
     * Số dư khởi tạo theo (mặt hàng, đơn giá): Σ {@code STOCK_INVENTORY_DETAIL.OPENING_QTY} thuộc các nút kho
     * {@code warehouseIds}, hàng thuộc Loại hàng {@code goodsCategoryId}, Ngày khởi tạo ({@code OPENING_DATE})
     * ≤ {@code cutoffDate} (the-kiem-ke.md §Số dư khởi tạo). Dòng sinh từ phiếu ({@code OPENING_QTY} NULL) không tính.
     * Native vì chỉ đọc 2 bảng tồn ở đúng chỗ này — không map entity riêng.
     */
    @Query(nativeQuery = true, value = """
            SELECT i.GOODS_ID, d.UNIT_PRICE, SUM(d.OPENING_QTY)
            FROM STOCK_INVENTORY_DETAIL d
            JOIN STOCK_INVENTORY i ON i.STOCK_INVENTORY_ID = d.STOCK_INVENTORY_ID
            JOIN GOODS g ON g.GOODS_ID = i.GOODS_ID
            WHERE d.OPENING_QTY IS NOT NULL
              AND d.UNIT_PRICE IS NOT NULL
              AND d.OPENING_DATE <= :cutoffDate
              AND i.WAREHOUSE_ID IN (:warehouseIds)
              AND g.GOODS_CATEGORY_ID = :goodsCategoryId
            GROUP BY i.GOODS_ID, d.UNIT_PRICE
            """)
    List<Object[]> sumOpeningQtyRows(@Param("warehouseIds") Collection<Long> warehouseIds,
                                     @Param("cutoffDate") LocalDate cutoffDate,
                                     @Param("goodsCategoryId") Long goodsCategoryId);

    /**
     * Tích lượng kho sử dụng (m²) theo TỪNG nút kho trong {@code warehouseIds} — chỉ hàng vật tư ghi {@code USED_AREA}.
     * Mỗi dòng tồn góp {@code USED_AREA} × (số lượng còn / số lượng nhập gốc), nên phần đã xuất kho được giải phóng
     * theo tỷ lệ; số lượng gốc = {@code OPENING_QTY}, hoặc Σ dòng biến động nhập của dòng tồn. Cùng công thức với
     * "m² còn lại" của Phiếu nhập kho (config-engine). Nút không có dòng nào mang tích lượng thì không có trong kết
     * quả. Trả {@code [WAREHOUSE_ID, Σ tích lượng]} — bên gọi tự cộng theo nhánh của từng thẻ.
     */
    @Query(nativeQuery = true, value = """
            SELECT i.WAREHOUSE_ID,
                   SUM(d.USED_AREA * COALESCE(d.QTY / NULLIF(COALESCE(d.OPENING_QTY,
                       (SELECT SUM(md.QTY) FROM STOCK_MOVEMENT_DETAIL md
                          JOIN STOCK_MOVEMENT m ON m.MOVEMENT_ID = md.MOVEMENT_ID
                         WHERE md.STOCK_INVENTORY_DETAIL_ID = d.STOCK_INVENTORY_DETAIL_ID
                           AND m.MOVEMENT_TYPE = 'IMPORT' AND md.QTY > 0)), 0), 1))
            FROM STOCK_INVENTORY_DETAIL d
            JOIN STOCK_INVENTORY i ON i.STOCK_INVENTORY_ID = d.STOCK_INVENTORY_ID
            WHERE d.USED_AREA IS NOT NULL
              AND i.WAREHOUSE_ID IN (:warehouseIds)
            GROUP BY i.WAREHOUSE_ID
            """)
    List<Object[]> sumUsedAreaByWarehouseRows(@Param("warehouseIds") Collection<Long> warehouseIds);

    /** Giá trị đang hiệu lực của một tham số AP_DOMAIN — vd Ngày khởi tạo hệ thống ({@code AppConstants.OpeningBalanceParam}). */
    @Query(nativeQuery = true, value = """
            SELECT VALUE FROM AP_DOMAIN
            WHERE TYPE = :type AND CODE = :code AND STATUS = 1
            """)
    List<String> activeParamValues(@Param("type") String type, @Param("code") String code);

    /**
     * Như {@link #sumOpeningQtyRows} nhưng KHÔNG lọc theo {@code OPENING_DATE} của từng dòng — dùng khi đã có Ngày khởi
     * tạo hệ thống (một mốc chung, bên gọi tự so với ngày kiểm kê).
     */
    @Query(nativeQuery = true, value = """
            SELECT i.GOODS_ID, d.UNIT_PRICE, SUM(d.OPENING_QTY)
            FROM STOCK_INVENTORY_DETAIL d
            JOIN STOCK_INVENTORY i ON i.STOCK_INVENTORY_ID = d.STOCK_INVENTORY_ID
            JOIN GOODS g ON g.GOODS_ID = i.GOODS_ID
            WHERE d.OPENING_QTY IS NOT NULL
              AND d.UNIT_PRICE IS NOT NULL
              AND i.WAREHOUSE_ID IN (:warehouseIds)
              AND g.GOODS_CATEGORY_ID = :goodsCategoryId
            GROUP BY i.GOODS_ID, d.UNIT_PRICE
            """)
    List<Object[]> sumAllOpeningQtyRows(@Param("warehouseIds") Collection<Long> warehouseIds,
                                        @Param("goodsCategoryId") Long goodsCategoryId);

    /** {@link #sumAllOpeningQtyRows} đổi sang {@link StockQtySum}. */
    default List<StockQtySum> sumAllOpeningQtyByGoodsAndPrice(Collection<Long> warehouseIds, Long goodsCategoryId) {
        return sumAllOpeningQtyRows(warehouseIds, goodsCategoryId).stream()
                .map(row -> new StockQtySum(((Number) row[0]).longValue(), (BigDecimal) row[1], (BigDecimal) row[2]))
                .toList();
    }

    /** Như {@link #sumOpeningQtyRows} nhưng lọc theo danh sách mặt hàng thay vì Loại hàng — Tồn của Thẻ kho. */
    @Query(nativeQuery = true, value = """
            SELECT i.GOODS_ID, d.UNIT_PRICE, SUM(d.OPENING_QTY)
            FROM STOCK_INVENTORY_DETAIL d
            JOIN STOCK_INVENTORY i ON i.STOCK_INVENTORY_ID = d.STOCK_INVENTORY_ID
            WHERE d.OPENING_QTY IS NOT NULL
              AND d.UNIT_PRICE IS NOT NULL
              AND d.OPENING_DATE <= :cutoffDate
              AND i.WAREHOUSE_ID IN (:warehouseIds)
              AND i.GOODS_ID IN (:goodsIds)
            GROUP BY i.GOODS_ID, d.UNIT_PRICE
            """)
    List<Object[]> sumOpeningQtyForGoodsRows(@Param("warehouseIds") Collection<Long> warehouseIds,
                                             @Param("goodsIds") Collection<Long> goodsIds,
                                             @Param("cutoffDate") LocalDate cutoffDate);

    /** {@link #sumOpeningQtyForGoodsRows} đổi sang {@link StockQtySum}. */
    default List<StockQtySum> sumOpeningQtyForGoods(Collection<Long> warehouseIds, Collection<Long> goodsIds,
                                                    LocalDate cutoffDate) {
        return sumOpeningQtyForGoodsRows(warehouseIds, goodsIds, cutoffDate).stream()
                .map(row -> new StockQtySum(((Number) row[0]).longValue(), (BigDecimal) row[1], (BigDecimal) row[2]))
                .toList();
    }

    /** {@link #sumOpeningQtyRows} đổi sang {@link StockQtySum} (Oracle trả NUMBER là BigDecimal). */
    default List<StockQtySum> sumOpeningQtyByGoodsAndPrice(Collection<Long> warehouseIds, LocalDate cutoffDate,
                                                          Long goodsCategoryId) {
        return sumOpeningQtyRows(warehouseIds, cutoffDate, goodsCategoryId).stream()
                .map(row -> new StockQtySum(((Number) row[0]).longValue(), (BigDecimal) row[1], (BigDecimal) row[2]))
                .toList();
    }
}
