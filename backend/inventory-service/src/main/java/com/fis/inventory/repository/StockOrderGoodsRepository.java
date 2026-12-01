package com.fis.inventory.repository;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Hàng theo Lệnh nhập kho — chỉ đọc, native SQL (đi qua StatementInspector phân quyền dữ liệu như các tra cứu khác).
 *
 * <p>Lần nhập thuộc lệnh khi (theo thứ tự tin cậy):
 * <ol>
 *   <li>{@code STOCK_MOVEMENT.ORDER_ID} = lệnh — ghi sổ kho tự điền từ liên kết {@code DOC_CROSS_REF LINK_TYPE='ORDER'} của
 *       phiếu nhập kho (ô "Số lệnh nhập kho", khoá {@code ORDER_NO});</li>
 *   <li>phiếu nhập có liên kết ORDER tới lệnh nhưng dòng biến động ghi trước khi gắn lệnh;</li>
 *   <li>phiếu CŨ chưa gắn lệnh: cùng QĐ với lệnh, lệnh đã duyệt VÀ QĐ đó chỉ có ĐÚNG 1 lệnh nhập kho đã duyệt — nhiều
 *       lệnh thì không đoán (hanx 17/10).</li>
 * </ol>
 *
 * <p>Xuất thường XOÁ dòng {@code STOCK_INVENTORY_DETAIL} nhưng để lại {@code STOCK_MOVEMENT_DETAIL} của lần nhập (không FK)
 * ⇒ "lần nhập có dòng chi tiết" đếm riêng trên {@code STOCK_MOVEMENT_DETAIL}, còn SL còn lại chỉ cộng dòng tồn còn tồn tại.
 */
@Repository
@RequiredArgsConstructor
public class StockOrderGoodsRepository {

    /** Mã giữ chỗ khi danh sách loại chứng từ rỗng — không loại chứng từ nào mang mã này. */
    static final String NO_DOC_TYPE = "-";
    static final String MATCH_ORDER = "ORDER";
    static final String MATCH_DECISION = "DECISION";

    /** Loại chứng từ LỆNH NHẬP: DOC_EXECUTION_CONFIG {@code import-order-doc-types} (bind {@code :importOrderTypes}), chiều nhập do DOC_HEADER.DIRECTION. */
    private static final String ORDER_TYPES = "(:importOrderTypes)";

    private static final String ORDER_BY_NO = """
            SELECT l.DOC_HEADER_ID, l.DOC_NO FROM DOC_HEADER l
             WHERE l.DOC_TYPE_CODE IN """ + ORDER_TYPES + """
               AND l.DIRECTION = 'IMPORT' AND l.STATUS = 1 AND l.DOC_NO = :orderNo
            """;

    /**
     * Lệnh ĐÃ DUYỆT của một QĐ — đếm "QĐ chỉ có 1 lệnh". Lệnh dự thảo / chờ duyệt / từ chối / huỷ không thể đã nhập hàng
     * nên không làm mơ hồ (đo DEV 17/10: QĐ có 1 lệnh Đã duyệt + 1 lệnh Từ chối là trường hợp phổ biến).
     */
    private static final String LIVE_ORDERS_OF_DECISION = """
            SELECT COUNT(*) FROM DOC_CROSS_REF rl
              JOIN DOC_HEADER l ON l.DOC_HEADER_ID = rl.DOC_HEADER_ID AND l.DOC_TYPE_CODE IN """ + ORDER_TYPES + """
                   AND l.DIRECTION = 'IMPORT' AND l.STATUS = 1 AND l.APPROVAL_STATUS = 'DaDuyet'
             WHERE rl.LINK_TYPE = 'DECISION' AND rl.LINK_DOC_HEADER_ID = rv.LINK_DOC_HEADER_ID
            """;

    private static final String MATCHED_BY = """
            CASE WHEN sm.ORDER_ID = :orderId
                   OR EXISTS (SELECT 1 FROM DOC_CROSS_REF ro WHERE ro.DOC_HEADER_ID = sm.VOUCHER_ID
                                AND ro.LINK_TYPE = 'ORDER' AND ro.LINK_DOC_HEADER_ID = :orderId)
                 THEN 'ORDER'
                 WHEN sm.ORDER_ID IS NULL
                  AND NOT EXISTS (SELECT 1 FROM DOC_CROSS_REF ro WHERE ro.DOC_HEADER_ID = sm.VOUCHER_ID
                                    AND ro.LINK_TYPE = 'ORDER')
                  AND EXISTS (SELECT 1 FROM DOC_CROSS_REF rv
                               WHERE rv.DOC_HEADER_ID = sm.VOUCHER_ID AND rv.LINK_TYPE = 'DECISION'
                                 AND EXISTS (SELECT 1 FROM DOC_CROSS_REF rl
                                               JOIN DOC_HEADER o ON o.DOC_HEADER_ID = rl.DOC_HEADER_ID
                                                    AND o.APPROVAL_STATUS = 'DaDuyet'
                                              WHERE rl.DOC_HEADER_ID = :orderId AND rl.LINK_TYPE = 'DECISION'
                                                AND rl.LINK_DOC_HEADER_ID = rv.LINK_DOC_HEADER_ID)
                                 AND (""" + LIVE_ORDERS_OF_DECISION + """
                                     ) = 1)
                 THEN 'DECISION' END
            """;

    /**
     * Lọc thô dùng được chỉ mục (ORDER_ID, VOUCHER_ID, DOC_CROSS_REF) — {@link #MATCHED_BY} mới quyết định lần nhập có thuộc
     * lệnh hay không; thiếu lọc này là mỗi lần gọi quét hết biến động nhập (bảng chỉ thêm, không xoá).
     */
    private static final String CANDIDATES = """
            AND (sm.ORDER_ID = :orderId
                 OR sm.VOUCHER_ID IN (SELECT ro.DOC_HEADER_ID FROM DOC_CROSS_REF ro
                                       WHERE ro.LINK_TYPE = 'ORDER' AND ro.LINK_DOC_HEADER_ID = :orderId)
                 OR sm.VOUCHER_ID IN (SELECT rv.DOC_HEADER_ID FROM DOC_CROSS_REF rl
                                        JOIN DOC_CROSS_REF rv ON rv.LINK_TYPE = 'DECISION'
                                             AND rv.LINK_DOC_HEADER_ID = rl.LINK_DOC_HEADER_ID
                                       WHERE rl.DOC_HEADER_ID = :orderId AND rl.LINK_TYPE = 'DECISION'))
            """;

    /** Dòng tồn chi tiết CÒN TỒN TẠI của lần nhập (đã xuất thường thì bị xoá khỏi STOCK_INVENTORY_DETAIL). */
    private static final String DETAIL = """
            FROM STOCK_MOVEMENT_DETAIL md
            JOIN STOCK_INVENTORY_DETAIL d ON d.STOCK_INVENTORY_DETAIL_ID = md.STOCK_INVENTORY_DETAIL_ID
            WHERE md.MOVEMENT_ID = sm.MOVEMENT_ID
            """;

    /** … và còn nằm trong kho (chưa xuất, không đang đi bảo hành / sửa chữa). */
    private static final String IN_STOCK = DETAIL + """
             AND d.EXPORT_VOUCHER_NO IS NULL AND COALESCE(d.GOODS_CONDITION, 'NORMAL') <> 'OUT_FOR_SERVICE'
            """;

    /** Phiếu kiểm nghiệm / kiểm tra chất lượng ĐÃ DUYỆT mới nhất gắn lệnh hoặc chính ngăn/lô của lần nhập. */
    private static final String LATEST_QUALITY_DOC = """
            (SELECT q.DOC_HEADER_ID FROM DOC_HEADER q
              WHERE q.DOC_TYPE_CODE IN (:qualityDocTypes) AND q.STATUS = 1 AND q.APPROVAL_STATUS = 'DaDuyet'
                AND (EXISTS (SELECT 1 FROM DOC_CROSS_REF rq WHERE rq.DOC_HEADER_ID = q.DOC_HEADER_ID
                               AND rq.LINK_TYPE = 'ORDER' AND rq.LINK_DOC_HEADER_ID = :orderId)
                     OR EXISTS (SELECT 1 FROM DOC_ATTR qa WHERE qa.DOC_HEADER_ID = q.DOC_HEADER_ID
                                  AND qa.FIELD_KEY IN ('WAREHOUSE_ID', 'LOT_ID', 'COMPARTMENT_ID')
                                  AND qa.VALUE = TO_CHAR(sm.WAREHOUSE_ID)))
              ORDER BY q.APPROVED_DATE DESC NULLS LAST, q.DOC_HEADER_ID DESC
              FETCH FIRST 1 ROWS ONLY)
            """;

    private static final String INNER = """
            SELECT sm.MOVEMENT_ID MOVEMENT_ID, sm.WAREHOUSE_ID WAREHOUSE_ID, sm.GOODS_ID GOODS_ID,
                   g.GOODS_CODE GOODS_CODE, g.GOODS_NAME GOODS_NAME, gc.CATEGORY_NAME CATEGORY_NAME,
                   COALESCE(uom.NAME, g.UOM) UOM_NAME, v.DOC_NO VOUCHER_NO,
                   COALESCE(sm.MOVEMENT_DATE, CAST(sm.APPROVED_AT AS DATE)) IMPORT_DATE,
                   ABS(sm.TOTAL_QTY) IMPORTED_QTY,
                   (SELECT COUNT(*) FROM STOCK_MOVEMENT_DETAIL mc WHERE mc.MOVEMENT_ID = sm.MOVEMENT_ID) DETAIL_COUNT,
                   (SELECT COALESCE(SUM(d.QTY), 0)\s""" + IN_STOCK + """
                   ) REMAINING_QTY,
                   (SELECT MIN(d.STORAGE_DEADLINE)\s""" + IN_STOCK + """
                   ) RECORDED_DEADLINE,
                   (SELECT MAX(CASE d.GOODS_CONDITION WHEN 'NEAR_EXPIRY' THEN 3 WHEN 'WARNING' THEN 2 ELSE 1 END)
                      """ + IN_STOCK + """
                   ) CONDITION_RANK,
                   (SELECT MAX(d.QUALITY_GRADE)\s""" + DETAIL + """
                   ) QUALITY_GRADE,
                   """ + LATEST_QUALITY_DOC + """
                    QUALITY_DOC_ID,
                   g.STORAGE_DURATION STORAGE_DURATION,
                   """ + MATCHED_BY + """
                    MATCHED_BY,
                   (SELECT COUNT(*)\s""" + DETAIL + """
                    AND d.GOODS_CONDITION = 'OUT_FOR_SERVICE') OUT_FOR_SERVICE_COUNT
              FROM STOCK_MOVEMENT sm
              JOIN GOODS g ON g.GOODS_ID = sm.GOODS_ID
              LEFT JOIN GOODS_CATEGORY gc ON gc.GOODS_CATEGORY_ID = g.GOODS_CATEGORY_ID
              LEFT JOIN AP_DOMAIN uom ON uom.TYPE = 'UNIT' AND uom.CODE = g.UOM
              LEFT JOIN DOC_HEADER v ON v.DOC_HEADER_ID = sm.VOUCHER_ID
             WHERE sm.MOVEMENT_TYPE = 'IMPORT' AND COALESCE(sm.MOVEMENT_STATUS, 'APPROVED') = 'APPROVED'
            """ + CANDIDATES;

    /**
     * Kết luận + cờ "không đạt" đọc theo khoá phiếu đã tìm 1 lần ở {@link #INNER}. Không đạt = cờ tự chấm
     * {@code AUTO_CONCLUSION=KHONG_DAT} hoặc kết quả ghi đúng "Không đạt…" (không bắt "Không phát hiện…").
     */
    private static final String MOVEMENTS = """
            SELECT t.MOVEMENT_ID, t.WAREHOUSE_ID, t.GOODS_ID, t.GOODS_CODE, t.GOODS_NAME, t.CATEGORY_NAME, t.UOM_NAME,
                   t.VOUCHER_NO, t.IMPORT_DATE, t.IMPORTED_QTY, t.DETAIL_COUNT, t.REMAINING_QTY, t.RECORDED_DEADLINE,
                   t.CONDITION_RANK, t.QUALITY_GRADE,
                   (SELECT DBMS_LOB.SUBSTR(q.CONCLUSION, 1000, 1) FROM DOC_HEADER q
                     WHERE q.DOC_HEADER_ID = t.QUALITY_DOC_ID) QUALITY_CONCLUSION,
                   CASE WHEN EXISTS (SELECT 1 FROM DOC_ATTR fa WHERE fa.DOC_HEADER_ID = t.QUALITY_DOC_ID
                                       AND ((fa.FIELD_KEY = 'AUTO_CONCLUSION' AND UPPER(fa.VALUE) = 'KHONG_DAT')
                                         OR (fa.FIELD_KEY = 'RESULT' AND UPPER(fa.VALUE) LIKE N'KHÔNG ĐẠT%')))
                        THEN 1 ELSE 0 END QUALITY_FAILED,
                   t.STORAGE_DURATION, t.MATCHED_BY, t.OUT_FOR_SERVICE_COUNT
              FROM (""" + INNER + """
                   ) t
             WHERE t.MATCHED_BY IS NOT NULL
             ORDER BY t.IMPORT_DATE DESC NULLS LAST, t.MOVEMENT_ID DESC
            """;

    private final EntityManager entityManager;

    /** Danh sách rỗng ⇒ không khớp dòng nào: bind một mã không tồn tại (IN rỗng không hợp lệ ở Oracle). */
    private static Collection<String> nonEmpty(Collection<String> types) {
        return types == null || types.isEmpty() ? List.of(NO_DOC_TYPE) : types;
    }

    /** [DOC_HEADER_ID, DOC_NO] của lệnh nhập kho theo số; rỗng nếu không có / ngoài phạm vi dữ liệu. */
    @SuppressWarnings("unchecked")
    public List<Object[]> findOrder(String orderNo, Collection<String> importOrderTypes) {
        return entityManager.createNativeQuery(ORDER_BY_NO).setParameter("orderNo", orderNo)
                .setParameter("importOrderTypes", nonEmpty(importOrderTypes)).getResultList();
    }

    /**
     * Các lần nhập thuộc lệnh, mới nhất trước. Cột: [0 movementId, 1 warehouseId, 2 goodsId, 3 goodsCode, 4 goodsName,
     * 5 categoryName, 6 uom, 7 voucherNo, 8 importDate, 9 importedQty, 10 detailCount, 11 remainingQty,
     * 12 recordedDeadline, 13 conditionRank (của phần còn trong kho), 14 qualityGrade, 15 qualityConclusion,
     * 16 qualityFailed, 17 storageDurationMonths, 18 matchedBy, 19 outForServiceCount].
     *
     * @param qualityDocTypes loại Phiếu kiểm nghiệm / kiểm tra chất lượng (DOC_EXECUTION_CONFIG order-goods-quality-doc-types)
     * @param importOrderTypes loại Lệnh nhập kho (DOC_EXECUTION_CONFIG import-order-doc-types)
     */
    @SuppressWarnings("unchecked")
    public List<Object[]> movementsOf(Long orderId, Collection<String> qualityDocTypes, Collection<String> importOrderTypes) {
        return entityManager.createNativeQuery(MOVEMENTS).setParameter("orderId", orderId)
                .setParameter("qualityDocTypes", nonEmpty(qualityDocTypes))
                .setParameter("importOrderTypes", nonEmpty(importOrderTypes)).getResultList();
    }
}
