package com.fis.inventory.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Thông tin đi kèm của các thẻ đã lọc (một trang) — sổ kho theo lô × QĐ, số QĐ, mặt hàng, serial, người ghi trên biên bản. Bộ
 * thẻ đã qua phân quyền dữ liệu ở {@link LotCardRepository}; các câu ở đây chỉ tra theo khoá của chính các thẻ đó.
 */
@Repository
@RequiredArgsConstructor
public class LotCardDetailRepository {

    private static final String APPROVED = "DaDuyet";

    /** Sổ kho nhập Đã duyệt của PNK Đã duyệt theo lô × số QĐ: [lô, số QĐ, mặt hàng (lớn nhất), tổng số lượng]. */
    private static final String LEDGER = """
            SELECT m.WAREHOUSE_ID, d.DOC_NO, MAX(m.GOODS_ID), SUM(m.TOTAL_QTY)
            FROM STOCK_MOVEMENT m
            JOIN DOC_HEADER v ON v.DOC_HEADER_ID = m.VOUCHER_ID
            JOIN DOC_HEADER d ON d.DOC_HEADER_ID = m.DECISION_ID
            WHERE m.MOVEMENT_TYPE = 'IMPORT' AND m.MOVEMENT_STATUS = 'APPROVED'
              AND v.STATUS = 1 AND v.APPROVAL_STATUS = :approved AND v.DOC_TYPE_CODE IN (:docTypes)
              AND %s
            GROUP BY m.WAREHOUSE_ID, d.DOC_NO
            """;

    /** Serial của sổ kho nhập theo lô × QĐ × mặt hàng: [lô, id QĐ, mặt hàng, serial]. */
    private static final String SERIALS = """
            SELECT m.WAREHOUSE_ID, m.DECISION_ID, m.GOODS_ID, s.SERIAL_NO
            FROM STOCK_MOVEMENT_DETAIL s
            JOIN STOCK_MOVEMENT m ON m.MOVEMENT_ID = s.MOVEMENT_ID
            JOIN DOC_HEADER v ON v.DOC_HEADER_ID = m.VOUCHER_ID
            WHERE m.MOVEMENT_TYPE = 'IMPORT' AND m.MOVEMENT_STATUS = 'APPROVED' AND s.SERIAL_NO IS NOT NULL
              AND v.STATUS = 1 AND v.APPROVAL_STATUS = :approved AND v.DOC_TYPE_CODE IN (:docTypes)
              AND %s AND %s
            ORDER BY s.SERIAL_NO, s.MOVEMENT_DETAIL_ID
            """;

    /** Mặt hàng: [id, tên, mô tả quy cách, tên ĐVT (AP_DOMAIN UNIT; không khớp thì mã)]. */
    private static final String GOODS = """
            SELECT g.GOODS_ID, g.GOODS_NAME, g.DESCRIPTION, COALESCE(u.NAME, g.UOM)
            FROM GOODS g
            LEFT JOIN AP_DOMAIN u ON u.TYPE = 'UNIT' AND u.CODE = g.UOM
            WHERE %s
            """;

    /** Giá trị một thuộc tính hàng hoá theo mã thuộc tính: [mặt hàng, nhãn giá trị]. */
    private static final String ATTRIBUTE = """
            SELECT a.GOODS_ID, COALESCE(v.VALUE_LABEL, a.ATTR_VALUE)
            FROM GOODS_ATTRIBUTE_ASSIGN a
            JOIN GOODS_ATTRIBUTE t ON t.ATTRIBUTE_ID = a.ATTRIBUTE_ID
            LEFT JOIN GOODS_ATTRIBUTE_VALUE v ON v.VALUE_ID = a.VALUE_ID
            WHERE t.ATTRIBUTE_CODE = :attributeCode AND COALESCE(a.STATUS, 1) = 1 AND %s
            ORDER BY a.GOODS_ID, a.SORT_ORDER, a.ASSIGN_ID
            """;

    /** Biên bản còn hiệu lực (không Từ chối / Đã hủy) mang số QĐ: [id, loại, số QĐ, lô (có thể nhiều, cách phẩy)]. */
    private static final String RECORDS = """
            SELECT h.DOC_HEADER_ID, h.DOC_TYPE_CODE, dn.VALUE, lot.VALUE
            FROM DOC_HEADER h
            JOIN DOC_ATTR dn ON dn.DOC_HEADER_ID = h.DOC_HEADER_ID AND dn.FIELD_KEY = 'DECISION_NO'
            LEFT JOIN DOC_ATTR lot ON lot.DOC_HEADER_ID = h.DOC_HEADER_ID AND lot.FIELD_KEY = 'LOT_ID'
            WHERE h.STATUS = 1 AND h.DOC_TYPE_CODE IN (:docTypes) AND h.APPROVAL_STATUS NOT IN (:excluded) AND %s
            ORDER BY h.DOC_HEADER_ID DESC
            """;

    private final EntityManager entityManager;

    @SuppressWarnings("unchecked")
    public List<Object[]> ledger(Collection<String> docTypes, Collection<Long> lots) {
        Map<String, Object> params = params(docTypes);
        return query(LEDGER.formatted(LotCardRepository.in("m.WAREHOUSE_ID", lots, "lots", params)), params)
                .getResultList();
    }

    @SuppressWarnings("unchecked")
    public List<Object[]> serials(Collection<String> docTypes, Collection<Long> lots, Collection<Long> decisions) {
        Map<String, Object> params = params(docTypes);
        String sql = SERIALS.formatted(LotCardRepository.in("m.WAREHOUSE_ID", lots, "lots", params),
                LotCardRepository.in("m.DECISION_ID", decisions, "decisions", params));
        return query(sql, params).getResultList();
    }

    /** [id, số văn bản] của các QĐ. */
    @SuppressWarnings("unchecked")
    public List<Object[]> docNos(Collection<Long> ids) {
        Map<String, Object> params = new LinkedHashMap<>();
        String sql = "SELECT h.DOC_HEADER_ID, h.DOC_NO FROM DOC_HEADER h WHERE "
                + LotCardRepository.in("h.DOC_HEADER_ID", ids, "ids", params);
        return query(sql, params).getResultList();
    }

    @SuppressWarnings("unchecked")
    public List<Object[]> goods(Collection<Long> ids) {
        Map<String, Object> params = new LinkedHashMap<>();
        return query(GOODS.formatted(LotCardRepository.in("g.GOODS_ID", ids, "ids", params)), params).getResultList();
    }

    @SuppressWarnings("unchecked")
    public List<Object[]> attribute(String attributeCode, Collection<Long> goodsIds) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("attributeCode", attributeCode);
        return query(ATTRIBUTE.formatted(LotCardRepository.in("a.GOODS_ID", goodsIds, "ids", params)), params)
                .getResultList();
    }

    @SuppressWarnings("unchecked")
    public List<Object[]> records(Collection<String> docTypes, Collection<String> excludedStatuses,
                                  Collection<String> decisionNos) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("docTypes", List.copyOf(docTypes));
        params.put("excluded", List.copyOf(excludedStatuses));
        return query(RECORDS.formatted(LotCardRepository.in("dn.VALUE", decisionNos, "decisions", params)), params)
                .getResultList();
    }

    /** Giá trị ô {@code fieldKey} ở đầu biên bản: [id, giá trị]. */
    @SuppressWarnings("unchecked")
    public List<Object[]> headerValues(Collection<Long> docIds, String fieldKey) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("fieldKey", fieldKey);
        String sql = "SELECT a.DOC_HEADER_ID, a.VALUE FROM DOC_ATTR a WHERE a.FIELD_KEY = :fieldKey AND "
                + LotCardRepository.in("a.DOC_HEADER_ID", docIds, "ids", params);
        return query(sql, params).getResultList();
    }

    /** Giá trị cột {@code fieldKey} của lưới {@code gridKey}, theo thứ tự dòng: [id, giá trị]. */
    @SuppressWarnings("unchecked")
    public List<Object[]> gridValues(Collection<Long> docIds, String gridKey, String fieldKey) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("gridKey", gridKey);
        params.put("fieldKey", fieldKey);
        String sql = "SELECT a.DOC_HEADER_ID, a.VALUE FROM DOC_GRID_ATTR a WHERE a.GRID_KEY = :gridKey"
                + " AND a.FIELD_KEY = :fieldKey AND " + LotCardRepository.in("a.DOC_HEADER_ID", docIds, "ids", params)
                + " ORDER BY a.DOC_HEADER_ID, a.ROW_NO";
        return query(sql, params).getResultList();
    }

    /** [tên đăng nhập, họ tên] của cán bộ đang hoạt động. */
    @SuppressWarnings("unchecked")
    public List<Object[]> userNames(Collection<String> usernames) {
        Map<String, Object> params = new LinkedHashMap<>();
        String sql = "SELECT u.USERNAME, u.FULL_NAME FROM SYNC_USER u WHERE u.STATUS = 1 AND "
                + LotCardRepository.in("u.USERNAME", usernames, "users", params);
        return query(sql, params).getResultList();
    }

    private static Map<String, Object> params(Collection<String> docTypes) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("approved", APPROVED);
        params.put("docTypes", List.copyOf(docTypes));
        return params;
    }

    private Query query(String sql, Map<String, Object> params) {
        Query query = entityManager.createNativeQuery(sql);
        params.forEach(query::setParameter);
        return query;
    }
}
