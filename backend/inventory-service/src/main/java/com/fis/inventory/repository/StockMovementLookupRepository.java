package com.fis.inventory.repository;

import com.fis.inventory.model.request.StockMovementFilterRequest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import java.util.*;

/** Native reads run through Hibernate's existing data-permission StatementInspector. No scope bypass. */
@Repository
@RequiredArgsConstructor
public class StockMovementLookupRepository {
    private static final String AND = " AND ";
    private final EntityManager entityManager;

    /**
     * Ngày biến động NGHIỆP VỤ = ngày nhập/xuất ghi trên phiếu ({@code MOVEMENT_DATE}, cho lùi ngày — thêm 12/10); dòng cũ
     * chưa có cột này thì lùi về thời điểm duyệt. md: "Lọc theo Ngày biến động" — trước 14/10 màn đọc {@code APPROVED_AT}
     * nên phiếu nhập ngày 13/10 duyệt ngày 14/10 hiện sai ngày và lọc sai ngày.
     */
    private static final String MOVEMENT_DAY = "COALESCE(CAST(sm.MOVEMENT_DATE AS TIMESTAMP), sm.APPROVED_AT)";

    /**
     * Chứng từ {@code h} còn hiệu lực trong chuỗi: Đã duyệt, HOẶC thuộc loại KHÔNG qua duyệt ({@code DOC_TYPE.REQUIRE_APPROVAL
     * = 0}) mà chưa hủy. QĐ nhập hàng (QDNH) không ký (hanx chốt 08/10) nên luôn ở Dự thảo — đòi Đã duyệt là mọi chuỗi
     * nhập theo QĐ không bao giờ "kết thúc", màn trống dù đã bấm Kết thúc nhập hàng (kiểm DEV 14/10).
     */
    private static final String EFFECTIVE_DOC = "(h.APPROVAL_STATUS = 'DaDuyet' OR (COALESCE(h.APPROVAL_STATUS, 'DuThao')"
            + " <> 'DaHuy' AND EXISTS (SELECT 1 FROM DOC_TYPE dt WHERE dt.DOC_TYPE_CODE = h.DOC_TYPE_CODE"
            + " AND COALESCE(dt.REQUIRE_APPROVAL, 1) = 0)))";

    private static final String FROM = """
            FROM STOCK_MOVEMENT sm
            JOIN DOC_HEADER v ON v.DOC_HEADER_ID = sm.VOUCHER_ID
            LEFT JOIN GOODS g ON g.GOODS_ID = sm.GOODS_ID
            LEFT JOIN GOODS_CATEGORY gc ON gc.GOODS_CATEGORY_ID = g.GOODS_CATEGORY_ID
            LEFT JOIN AP_DOMAIN u ON u.TYPE = 'UNIT' AND u.CODE = g.UOM
            WHERE sm.MOVEMENT_TYPE IN ('IMPORT','EXPORT') AND sm.APPROVED_AT IS NOT NULL
              AND sm.MOVEMENT_STATUS = 'APPROVED'
              AND v.APPROVAL_STATUS = 'DaDuyet' AND COALESCE(v.STATUS,1) = 1
              AND v.DIRECTION = sm.MOVEMENT_TYPE
            """;
    private static final String SELECT = """
            SELECT sm.MOVEMENT_ID, sm.WAREHOUSE_ID, sm.GOODS_ID, gc.CATEGORY_NAME,
                   g.GOODS_CODE, g.GOODS_NAME, ABS(sm.TOTAL_QTY), g.UOM,
                   sm.MOVEMENT_TYPE, COALESCE(CAST(sm.MOVEMENT_DATE AS TIMESTAMP), sm.APPROVED_AT), sm.VOUCHER_ID, v.DOC_NO,
                   sm.ORDER_ID, sm.DECISION_ID, COALESCE(u.NAME, g.UOM)
            """;

    public record Criteria(String where, Map<String, Object> params) { }

    public Criteria criteria(StockMovementFilterRequest filter, Set<Long> completed,
            Set<Long> warehouseIds, Set<Long> keywordWarehouseIds) {
        Map<String, Object> params = new LinkedHashMap<>();
        StringBuilder where = new StringBuilder(FROM);
        if (filter.getMovementId() != null) {
            where.append(" AND sm.MOVEMENT_ID = :movementId"); params.put("movementId", filter.getMovementId());
        }
        String finished = in("v.DOC_HEADER_ID", completed, "finished", params);
        where.append(" AND (").append(finished).append(" OR ")
                .append(in("sm.DECISION_ID", completed, "decisions", params)).append(" OR ")
                .append(in("sm.ORDER_ID", completed, "orders", params)).append(")");
        if (filter.getWarehouseId() != null) where.append(AND)
                .append(in("sm.WAREHOUSE_ID", warehouseIds, "warehouses", params));
        if (filter.getGoodsCategoryId() != null) {
            where.append(" AND g.GOODS_CATEGORY_ID = :category"); params.put("category", filter.getGoodsCategoryId());
        }
        if (filter.getGoodsId() != null) {
            where.append(" AND sm.GOODS_ID = :goods"); params.put("goods", filter.getGoodsId());
        }
        if (filter.getMovementType() != null && !filter.getMovementType().isBlank()) {
            where.append(" AND sm.MOVEMENT_TYPE = :direction"); params.put("direction", filter.getMovementType());
        }
        if (filter.getFromDate() != null) {
            where.append(AND + MOVEMENT_DAY + " >= :fromDate"); params.put("fromDate", filter.getFromDate().atStartOfDay());
        }
        if (filter.getToDate() != null) {
            where.append(AND + MOVEMENT_DAY + " < :toDate"); params.put("toDate", filter.getToDate().plusDays(1).atStartOfDay());
        }
        if (filter.getKeyword() != null && !filter.getKeyword().isBlank()) {
            where.append(" AND (UPPER(g.GOODS_CODE) LIKE :keyword ESCAPE '\\'"
                    + " OR UPPER(g.GOODS_NAME) LIKE :keyword ESCAPE '\\'"
                    + " OR UPPER(gc.CATEGORY_NAME) LIKE :keyword ESCAPE '\\'"
                    + " OR UPPER(COALESCE(u.NAME, g.UOM)) LIKE :keyword ESCAPE '\\'"
                    + " OR TO_CHAR(ABS(sm.TOTAL_QTY)) LIKE :keyword ESCAPE '\\'"
                    + " OR TO_CHAR(" + MOVEMENT_DAY + ",'DD/MM/YYYY') LIKE :keyword ESCAPE '\\'"
                    + " OR TO_CHAR(" + MOVEMENT_DAY + ",'YYYY-MM-DD') LIKE :keyword ESCAPE '\\'"
                    + " OR UPPER(CASE sm.MOVEMENT_TYPE WHEN 'IMPORT' THEN 'Nhập' ELSE 'Xuất' END) LIKE :keyword ESCAPE '\\'"
                    + " OR UPPER(v.DOC_NO) LIKE :keyword ESCAPE '\\' OR ")
                    .append(in("sm.WAREHOUSE_ID", keywordWarehouseIds, "keywordWarehouses", params)).append(")");
            params.put("keyword", "%" + filter.getKeyword().trim().toUpperCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
        }
        return new Criteria(where.toString(), params);
    }

    /** Split Oracle IN clauses at 900 items, including searches below a large warehouse branch. */
    private static String in(String column, Collection<Long> ids, String prefix, Map<String, Object> params) {
        if (ids == null || ids.isEmpty()) return "1 = 0";
        List<Long> list = new ArrayList<>(ids);
        List<String> clauses = new ArrayList<>();
        for (int start = 0; start < list.size(); start += 900) {
            String key = prefix + start;
            params.put(key, list.subList(start, Math.min(start + 900, list.size())));
            clauses.add(column + " IN (:" + key + ")");
        }
        return "(" + String.join(" OR ", clauses) + ")";
    }

    public long count(Criteria criteria) {
        return ((Number) query("SELECT COUNT(*) " + criteria.where(), criteria.params()).getSingleResult()).longValue();
    }

    @SuppressWarnings("unchecked")
    public List<Object[]> search(Criteria criteria, int offset, int size) {
        return query(SELECT + criteria.where() + " ORDER BY " + MOVEMENT_DAY + " DESC, sm.MOVEMENT_ID DESC",
                criteria.params())
                .setFirstResult(offset).setMaxResults(size).getResultList();
    }

    @SuppressWarnings("unchecked")
    public List<Long> finishedDocuments() {
        List<Number> ids = entityManager.createNativeQuery("""
                SELECT h.DOC_HEADER_ID FROM DOC_HEADER h
                WHERE """ + EFFECTIVE_DOC + """
                  AND COALESCE(h.STATUS,1) = 1
                  AND (h.EXECUTION_STATUS = 'HoanThanh' OR EXISTS (
                    SELECT 1 FROM DOC_ATTR a WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID
                      AND a.FIELD_KEY = 'EXEC_FINISHED_AT' AND TRIM(a.VALUE) IS NOT NULL))
                """).getResultList();
        return ids.stream().map(Number::longValue).toList();
    }

    public List<Long> decisionChildren(Set<Long> parents) {
        Map<String, Object> params = new LinkedHashMap<>();
        String condition = in("r.LINK_DOC_HEADER_ID", parents, "parents", params);
        return ids("SELECT DISTINCT h.DOC_HEADER_ID FROM DOC_HEADER h JOIN DOC_CROSS_REF r"
                + " ON r.DOC_HEADER_ID = h.DOC_HEADER_ID WHERE r.LINK_TYPE = 'DECISION'"
                + " AND COALESCE(h.STATUS,1) = 1 AND " + condition, params);
    }

    public List<Long> sourceDocuments(Set<Long> children) {
        Map<String, Object> params = new LinkedHashMap<>();
        String condition = in("r.DOC_HEADER_ID", children, "children", params);
        return ids("SELECT DISTINCT r.LINK_DOC_HEADER_ID FROM DOC_CROSS_REF r"
                + " WHERE r.LINK_DOC_HEADER_ID IS NOT NULL AND r.LINK_TYPE <> 'PLAN' AND " + condition, params);
    }

    @SuppressWarnings("unchecked")
    public List<Object[]> documents(Set<Long> ancestors, Set<Long> anchors, Long voucherId,
            String voucherNo, String direction, String orderNo, Long orderId, Collection<String> voucherTypes) {
        Map<String, Object> params = new LinkedHashMap<>();
        String own = in("h.DOC_HEADER_ID", ancestors, "ancestors", params);
        String linked = in("r.LINK_DOC_HEADER_ID", anchors, "anchors", params);
        params.put("voucherId", voucherId); params.put("voucherNo", voucherNo);
        params.put("direction", direction); params.put("orderNo", orderNo == null ? "" : orderNo);
        params.put("orderId", orderId == null ? -1L : orderId);
        // Phiếu nhập/xuất kho: chỉ phiếu của chính lần biến động này (loại lấy từ DOC_EXECUTION_CONFIG). Rỗng ⇒ không khớp (1 = 0),
        // như các chỗ khác — không âm thầm nới điều kiện.
        String notVoucher = "1 = 0";
        if (voucherTypes != null && !voucherTypes.isEmpty()) {
            notVoucher = "h.DOC_TYPE_CODE NOT IN (:voucherTypes)";
            params.put("voucherTypes", new ArrayList<>(new LinkedHashSet<>(voucherTypes)));
        }
        return query("""
                SELECT h.DOC_HEADER_ID, h.DOC_TYPE_CODE, COALESCE(t.NAME,h.DOC_TYPE_CODE), h.DOC_NO,
                       (SELECT MAX(a.VALUE) FROM DOC_ATTR a WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID
                          AND a.FIELD_KEY = 'DOC_DATE'), h.APPROVED_DATE, h.CREATED_AT, h.CREATED_BY
                FROM DOC_HEADER h LEFT JOIN DOC_TYPE t ON t.DOC_TYPE_CODE = h.DOC_TYPE_CODE
                WHERE """ + EFFECTIVE_DOC + " AND COALESCE(h.STATUS,1) = 1 AND (" + own + " OR (h.DIRECTION = :direction"
                + " AND (h.VOUCHER_NO IS NULL OR h.VOUCHER_NO = :voucherNo)"
                + " AND (h.ORDER_NO IS NULL OR h.ORDER_NO = :orderNo)"
                + " AND (" + notVoucher + " OR h.DOC_HEADER_ID = :voucherId)"
                // Lệnh nhập/xuất = loại chứng từ thuộc nhóm DOC_GROUP 'ORDER': chỉ lệnh của chính lần biến động này.
                + " AND (h.DOC_TYPE_CODE NOT IN (SELECT ot.DOC_TYPE_CODE FROM DOC_TYPE ot WHERE ot.DOC_GROUP = 'ORDER')"
                + " OR h.DOC_HEADER_ID = :orderId)"
                + " AND NOT EXISTS (SELECT 1 FROM DOC_CROSS_REF otherRef WHERE otherRef.DOC_HEADER_ID = h.DOC_HEADER_ID"
                + " AND ((otherRef.LINK_TYPE = 'VOUCHER' AND otherRef.LINK_DOC_HEADER_ID <> :voucherId)"
                + " OR (otherRef.LINK_TYPE = 'ORDER' AND otherRef.LINK_DOC_HEADER_ID <> :orderId)))"
                + " AND EXISTS (SELECT 1 FROM DOC_CROSS_REF r WHERE r.DOC_HEADER_ID = h.DOC_HEADER_ID AND "
                + linked + "))) ORDER BY h.CREATED_AT, h.DOC_HEADER_ID", params).getResultList();
    }

    public String documentNo(Long id) {
        if (id == null) return null;
        List<?> values = entityManager.createNativeQuery("SELECT DOC_NO FROM DOC_HEADER WHERE DOC_HEADER_ID = :id")
                .setParameter("id", id).getResultList();
        return values.isEmpty() ? null : String.valueOf(values.getFirst());
    }

    public Long linkedId(Long id, String type) {
        List<Long> values = ids("SELECT LINK_DOC_HEADER_ID FROM DOC_CROSS_REF WHERE DOC_HEADER_ID = :id"
                + " AND LINK_TYPE = :type AND LINK_DOC_HEADER_ID IS NOT NULL ORDER BY SEQ_NO", Map.of("id", id, "type", type));
        return values.isEmpty() ? null : values.getFirst();
    }

    @SuppressWarnings("unchecked")
    private List<Long> ids(String sql, Map<String, Object> params) {
        List<Number> values = query(sql, params).getResultList();
        return values.stream().map(Number::longValue).toList();
    }

    public List<Object[]> byId(Criteria criteria, Long id) {
        Map<String, Object> params = new LinkedHashMap<>(criteria.params()); params.put("id", id);
        return rows(SELECT + criteria.where() + " AND sm.MOVEMENT_ID = :id", params);
    }

    @SuppressWarnings("unchecked")
    private List<Object[]> rows(String sql, Map<String, Object> params) { return query(sql, params).getResultList(); }

    private Query query(String sql, Map<String, Object> params) {
        Query query = entityManager.createNativeQuery(sql);
        params.forEach(query::setParameter);
        return query;
    }
}
