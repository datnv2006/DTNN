package com.fis.inventory.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Truy vấn chỉ đọc của màn Thẻ lô hàng (the-lo-hang.md). Native SQL đi qua StatementInspector phân quyền dữ liệu: nút kho của thẻ
 * phải nằm trong {@code V_NH_WAREHOUSE} (luật DATA_PERMISSION {@code inPermittedWarehouseTree} chèn vào truy vấn con), các bảng
 * có luật khác ({@code DOC_HEADER}) cũng được chèn như mọi màn.
 *
 * <p>Mọi giá trị người dùng đều là tham số bind; tên bảng/cột/thứ tự sắp xếp cố định trong code (không nhận từ request).</p>
 */
@Repository
@RequiredArgsConstructor
public class LotCardRepository {

    /** Oracle giới hạn 1000 phần tử mỗi IN — tách ở 512 (lũy thừa của 2, xem {@link #in}). */
    private static final int IN_CHUNK = 512;
    private static final String APPROVED = "DaDuyet";

    /**
     * BB nhập đầy kho Đã duyệt, mỗi biên bản 1 dòng: [id, số BB, ngày bắt đầu, ngày kết thúc, lô, ngăn, số QĐ, số lượng, số bao,
     * tên hàng, tổng số thẻ]. Ngày lọc theo cột {@code DOC_HEADER.START_DATE} (= ô Thời gian nhập kho từ).
     */
    private static final String FULL_STOCK = """
            SELECT c.DOC_HEADER_ID, c.DOC_NO, c.START_DATE, c.END_DATE, c.LOT_ID, c.COMPARTMENT_ID, c.DECISION_NO,
                   c.ACTUAL_QTY, c.BAG_QTY, c.GOODS_NAME, COUNT(*) OVER () TOTAL
            FROM (SELECT h.DOC_HEADER_ID, h.DOC_NO, h.START_DATE, h.END_DATE,
                         MAX(CASE WHEN a.FIELD_KEY = 'LOT_ID' THEN a.VALUE END) LOT_ID,
                         MAX(CASE WHEN a.FIELD_KEY = 'COMPARTMENT_ID' THEN a.VALUE END) COMPARTMENT_ID,
                         MAX(CASE WHEN a.FIELD_KEY = 'DECISION_NO' THEN a.VALUE END) DECISION_NO,
                         MAX(CASE WHEN a.FIELD_KEY = 'ACTUAL_QTY' THEN a.VALUE END) ACTUAL_QTY,
                         MAX(CASE WHEN a.FIELD_KEY = 'BAG_QTY' THEN a.VALUE END) BAG_QTY,
                         MAX(CASE WHEN a.FIELD_KEY = 'GOODS_NAME' THEN a.VALUE END) GOODS_NAME,
                         MAX(CASE WHEN a.FIELD_KEY = 'GOODS_CATEGORY_CODE' THEN a.VALUE END) CATEGORY_CODE,
                         MAX(CASE WHEN a.FIELD_KEY = 'GOODS_CLASS' THEN a.VALUE END) GOODS_CLASS
                  FROM DOC_HEADER h
                  JOIN DOC_ATTR a ON a.DOC_HEADER_ID = h.DOC_HEADER_ID
                   AND a.FIELD_KEY IN ('LOT_ID', 'COMPARTMENT_ID', 'DECISION_NO', 'ACTUAL_QTY', 'BAG_QTY', 'GOODS_NAME',
                                       'GOODS_CATEGORY_CODE', 'GOODS_CLASS')
                  WHERE h.STATUS = 1 AND h.APPROVAL_STATUS = :approved AND h.DOC_TYPE_CODE IN (:docTypes)%s
                  GROUP BY h.DOC_HEADER_ID, h.DOC_NO, h.START_DATE, h.END_DATE) c
            WHERE UPPER(COALESCE(c.CATEGORY_CODE, c.GOODS_CLASS)) = :categoryCode
              AND COALESCE(c.LOT_ID, c.COMPARTMENT_ID) IN (SELECT TO_CHAR(vw.WAREHOUSE_ID) FROM V_NH_WAREHOUSE vw)%s
            """;

    /**
     * Vật tư: sổ kho nhập Đã duyệt của Phiếu nhập kho Đã duyệt, gom theo lô × QĐ × mặt hàng: [lô, id QĐ, mặt hàng, ngày PNK sớm
     * nhất, muộn nhất, tổng số lượng, tổng số thẻ].
     */
    private static final String RECEIPTS = """
            SELECT m.WAREHOUSE_ID, m.DECISION_ID, m.GOODS_ID, MIN(m.MOVEMENT_DATE), MAX(m.MOVEMENT_DATE), SUM(m.TOTAL_QTY),
                   COUNT(*) OVER () TOTAL
            FROM STOCK_MOVEMENT m
            JOIN DOC_HEADER v ON v.DOC_HEADER_ID = m.VOUCHER_ID
            JOIN GOODS g ON g.GOODS_ID = m.GOODS_ID
            WHERE m.MOVEMENT_TYPE = 'IMPORT' AND m.MOVEMENT_STATUS = 'APPROVED'
              AND v.STATUS = 1 AND v.APPROVAL_STATUS = :approved AND v.DOC_TYPE_CODE IN (:docTypes)
              AND g.GOODS_CATEGORY_ID = :goodsCategoryId
              AND m.WAREHOUSE_ID IN (SELECT vw.WAREHOUSE_ID FROM V_NH_WAREHOUSE vw)%s
            GROUP BY m.WAREHOUSE_ID, m.DECISION_ID, m.GOODS_ID
            HAVING 1 = 1%s
            """;

    private final EntityManager entityManager;

    /** SQL đã dựng + tham số, dùng chung cho đếm và lấy trang. */
    public record Criteria(String sql, String orderBy, Map<String, Object> params) {
    }

    /**
     * @param locations nút kho (chính nút chọn + nút con) — {@code null} = không lọc; {@code docIds} {@code null} = không lọc theo
     *                  khoá (In thẻ truyền id biên bản)
     */
    public Criteria fullStock(Collection<String> docTypes, String categoryCode, LocalDate from, LocalDate to,
                              Collection<Long> locations, Collection<Long> docIds) {
        Map<String, Object> params = base(docTypes);
        params.put("categoryCode", categoryCode);
        StringBuilder inner = new StringBuilder();
        if (from != null) {
            inner.append(" AND h.START_DATE >= :fromDate");
            params.put("fromDate", from);
        }
        if (to != null) {
            inner.append(" AND h.START_DATE < :toDate");
            params.put("toDate", to.plusDays(1));
        }
        if (docIds != null) {
            inner.append(" AND ").append(in("h.DOC_HEADER_ID", docIds, "docIds", params));
        }
        String outer = locations == null ? ""
                : " AND " + in("COALESCE(c.LOT_ID, c.COMPARTMENT_ID)", locations.stream().map(String::valueOf).toList(),
                "locations", params);
        return new Criteria(FULL_STOCK.formatted(inner, outer), " ORDER BY c.START_DATE DESC, c.DOC_HEADER_ID DESC", params);
    }

    /** Như {@link #fullStock}; {@code lots}/{@code decisions}/{@code goods} khác {@code null} = In thẻ (lọc đúng khoá ở service). */
    public Criteria receipts(Collection<String> docTypes, Long goodsCategoryId, LocalDate from, LocalDate to,
                             Collection<Long> locations, Collection<Long> decisions, Collection<Long> goods) {
        Map<String, Object> params = base(docTypes);
        params.put("goodsCategoryId", goodsCategoryId);
        StringBuilder where = new StringBuilder();
        if (locations != null) {
            where.append(" AND ").append(in("m.WAREHOUSE_ID", locations, "locations", params));
        }
        if (decisions != null) {
            where.append(" AND ").append(in("m.DECISION_ID", decisions, "decisions", params));
        }
        if (goods != null) {
            where.append(" AND ").append(in("m.GOODS_ID", goods, "goods", params));
        }
        StringBuilder having = new StringBuilder();
        if (from != null) {
            having.append(" AND MIN(m.MOVEMENT_DATE) >= :fromDate");
            params.put("fromDate", from);
        }
        if (to != null) {
            having.append(" AND MIN(m.MOVEMENT_DATE) < :toDate");
            params.put("toDate", to.plusDays(1));
        }
        return new Criteria(RECEIPTS.formatted(where, having),
                " ORDER BY MIN(m.MOVEMENT_DATE) DESC, m.WAREHOUSE_ID DESC, m.DECISION_ID DESC, m.GOODS_ID DESC", params);
    }

    public long count(Criteria criteria) {
        return ((Number) query("SELECT COUNT(*) FROM (" + criteria.sql() + ") n", criteria.params())
                .getSingleResult()).longValue();
    }

    /**
     * Một trang; khoá phụ id trong {@code ORDER BY} để lật trang không trùng/mất dòng. Cột CUỐI mỗi dòng = tổng số thẻ khớp điều
     * kiện ({@code COUNT(*) OVER ()}) — đỡ một lượt chạy câu đếm riêng (luật phạm vi DOC_HEADER tốn ~0,2 s mỗi lượt).
     */
    @SuppressWarnings("unchecked")
    public List<Object[]> page(Criteria criteria, int offset, int size) {
        return query(criteria.sql() + criteria.orderBy(), criteria.params())
                .setFirstResult(offset).setMaxResults(size).getResultList();
    }

    private static Map<String, Object> base(Collection<String> docTypes) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("approved", APPROVED);
        params.put("docTypes", List.copyOf(docTypes));
        return params;
    }

    /**
     * IN tách theo {@link #IN_CHUNK}; tập rỗng = không khớp dòng nào. Mỗi khúc đệm lên lũy thừa của 2 (lặp phần tử cuối) để số
     * tham số chỉ rơi vào vài mức cố định — mỗi nút kho có số nút con khác nhau, không đệm thì câu SQL khác nhau theo từng nút
     * và Oracle phải phân tích lại (đo DEV 03/11: lần đầu mỗi nút 1,2–1,8 s, lần sau 0,8 s).
     */
    static String in(String column, Collection<?> values, String prefix, Map<String, Object> params) {
        if (values == null || values.isEmpty()) {
            return "1 = 0";
        }
        List<?> list = new ArrayList<>(new LinkedHashSet<>(values));
        List<String> clauses = new ArrayList<>();
        for (int start = 0; start < list.size(); start += IN_CHUNK) {
            String key = prefix + start;
            params.put(key, padded(list.subList(start, Math.min(start + IN_CHUNK, list.size()))));
            clauses.add(column + " IN (:" + key + ")");
        }
        return "(" + String.join(" OR ", clauses) + ")";
    }

    static List<Object> padded(List<?> chunk) {
        int size = Integer.highestOneBit(chunk.size());
        size = size == chunk.size() ? size : size << 1;
        List<Object> out = new ArrayList<>(chunk);
        while (out.size() < size) {
            out.add(chunk.get(chunk.size() - 1));
        }
        return out;
    }

    private Query query(String sql, Map<String, Object> params) {
        Query query = entityManager.createNativeQuery(sql);
        params.forEach(query::setParameter);
        return query;
    }
}
