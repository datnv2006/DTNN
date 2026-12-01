package com.fis.category.repository.partner;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.fis.category.repository.partner.PartnerNativeQuery.in;
import static com.fis.category.repository.partner.PartnerNativeQuery.rows;

/**
 * Dữ liệu xuất cấp — API 6 cung cấp cho Liên danh. BA chốt 22/10: lấy theo PHIẾU XUẤT KHO ĐÃ DUYỆT của quyết định
 * (mã loại phiếu = DOC_EXECUTION_CONFIG {@code export-issue-doc-types}); thông tin chung của quyết định đọc ở Quyết định
 * xuất hàng đã duyệt cùng số (loại = {@code partner-export-decision-doc-types}). Mã loại do service truyền vào, bind tham số.
 *
 * <p>Thông tin chung nằm ở {@code DOC_HEADER} + {@code DOC_ATTR}, dòng hàng ở {@code DOC_GRID_ATTR} lưới {@code GOODS}
 * (1 ô = 1 dòng {@code ROW_NO × FIELD_KEY}).</p>
 *
 * @since 22/10/2026
 */
@Repository
@RequiredArgsConstructor
public class PartnerExportDecisionRepository {

    public static final String GRID_KEY = "GOODS";

    private static final String APPROVED = " AND h.APPROVAL_STATUS = 'DaDuyet' AND COALESCE(h.STATUS, 1) = 1";

    private final EntityManager entityManager;

    /** Quyết định xuất hàng đã duyệt khớp số (Số QĐ hoặc Số chứng từ): [DOC_HEADER_ID, DECISION_NO, DOC_NO, DOC_DATE]. */
    public List<Object[]> decisions(Collection<String> decisionTypes, String decisionNo) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("decisionNo", decisionNo);
        return rows(entityManager, "SELECT h.DOC_HEADER_ID, h.DECISION_NO, h.DOC_NO, h.DOC_DATE FROM DOC_HEADER h"
                + " WHERE " + in("h.DOC_TYPE_CODE", decisionTypes, "decisionTypes", params) + APPROVED
                + " AND (h.DECISION_NO = :decisionNo OR h.DOC_NO = :decisionNo)"
                + " ORDER BY h.DOC_DATE, h.DOC_HEADER_ID", params);
    }

    /**
     * Phiếu xuất kho đã duyệt của quyết định — Số QĐ ở cột {@code DECISION_NO} hoặc trường động cùng tên (dữ liệu DEV
     * có phiếu chỉ ghi ở trường động): [DOC_HEADER_ID, DOC_NO, DOC_DATE].
     */
    public List<Object[]> vouchers(Collection<String> voucherTypes, String decisionNo) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("decisionNo", decisionNo);
        return rows(entityManager, "SELECT h.DOC_HEADER_ID, h.DOC_NO, h.DOC_DATE FROM DOC_HEADER h"
                + " WHERE " + in("h.DOC_TYPE_CODE", voucherTypes, "voucherTypes", params) + APPROVED
                + " AND (h.DECISION_NO = :decisionNo OR EXISTS (SELECT 1 FROM DOC_ATTR a"
                + " WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID AND a.FIELD_KEY = 'DECISION_NO' AND a.VALUE = :decisionNo))"
                + " ORDER BY h.DOC_DATE, h.DOC_HEADER_ID", params);
    }

    /** Trường động phần chung: [DOC_HEADER_ID, FIELD_KEY, VALUE]. */
    public List<Object[]> attrs(Collection<Long> headerIds, Collection<String> fieldKeys) {
        Map<String, Object> params = new LinkedHashMap<>();
        return rows(entityManager, "SELECT DOC_HEADER_ID, FIELD_KEY, VALUE FROM DOC_ATTR WHERE "
                + in("DOC_HEADER_ID", headerIds, "ids", params) + " AND "
                + in("FIELD_KEY", fieldKeys, "keys", params), params);
    }

    /** Ô của lưới hàng hóa: [DOC_HEADER_ID, ROW_NO, FIELD_KEY, VALUE]. */
    public List<Object[]> gridCells(Collection<Long> headerIds) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("gridKey", GRID_KEY);
        return rows(entityManager, "SELECT DOC_HEADER_ID, ROW_NO, FIELD_KEY, VALUE FROM DOC_GRID_ATTR WHERE GRID_KEY = :gridKey"
                + " AND " + in("DOC_HEADER_ID", headerIds, "ids", params)
                + " ORDER BY DOC_HEADER_ID, ROW_NO", params);
    }
}
