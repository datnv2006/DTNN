package com.fis.inventory.repository;

import com.fis.inventory.model.request.StockInventoryFilterRequest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Truy vấn chỉ đọc cho màn Tra cứu hàng tồn kho. Native SQL vẫn đi qua StatementInspector phân quyền dữ liệu.
 *
 * <p>ĐVT: {@code GOODS.UOM} lưu mã UNIT ({@code 11}) ⇒ tra tên qua {@code AP_DOMAIN TYPE='UNIT'},
 * không khớp thì hiện nguyên giá trị.</p>
 *
 * <p>Nguồn: {@code STOCK_INVENTORY} (tồn + tổng tạm giữ) và {@code STOCK_INVENTORY_DETAIL} (serial). Serial đang bị
 * giữ = có dòng {@code STOCK_MOVEMENT_DETAIL} thuộc {@code STOCK_MOVEMENT} có {@code MOVEMENT_STATUS='HOLD'}.</p>
 */
@Repository
@RequiredArgsConstructor
public class StockInventoryLookupRepository {

    /** Oracle giới hạn 1000 phần tử mỗi IN — tách ở 900. */
    private static final int IN_CHUNK = 900;
    private static final String COL_WAREHOUSE_ID = "si.WAREHOUSE_ID";

    private static final String FROM = """
            FROM STOCK_INVENTORY si
            JOIN GOODS g ON g.GOODS_ID = si.GOODS_ID
            LEFT JOIN GOODS_CATEGORY gc ON gc.GOODS_CATEGORY_ID = g.GOODS_CATEGORY_ID
            LEFT JOIN AP_DOMAIN uom ON uom.TYPE = 'UNIT' AND uom.CODE = g.UOM
            WHERE 1 = 1
            """;

    private static final String SELECT = """
            SELECT si.STOCK_INVENTORY_ID, si.WAREHOUSE_ID, si.GOODS_ID, gc.CATEGORY_NAME, g.GOODS_CODE, g.GOODS_NAME,
                   COALESCE(si.TOTAL_QTY, 0), COALESCE(si.HOLD_QTY, 0), COALESCE(uom.NAME, g.UOM), g.MANAGE_SERIAL
            """;

    /** Serial còn trong kho = dòng chi tiết có SERIAL_NO và chưa ra khỏi kho đi bảo hành/sửa chữa. */
    private static final String SERIAL_FROM = """
            FROM STOCK_INVENTORY_DETAIL d
            WHERE d.STOCK_INVENTORY_ID = :id AND d.SERIAL_NO IS NOT NULL
              AND COALESCE(d.GOODS_CONDITION, 'NORMAL') <> 'OUT_FOR_SERVICE'
            """;

    /** Tên hình thức xuất của dòng đang giữ serial; NULL = serial không bị giữ. Chưa khai tên thì trả mã. */
    private static final String HOLD_REASON = """
            (SELECT MAX(COALESCE(ad.NAME, m.METHOD, 'HOLD'))
               FROM STOCK_MOVEMENT_DETAIL md
               JOIN STOCK_MOVEMENT m ON m.MOVEMENT_ID = md.MOVEMENT_ID
               LEFT JOIN AP_DOMAIN ad ON ad.TYPE = 'METHOD' AND ad.CODE = m.METHOD
              WHERE md.STOCK_INVENTORY_DETAIL_ID = d.STOCK_INVENTORY_DETAIL_ID
                AND m.MOVEMENT_STATUS = 'HOLD')
            """;

    private final EntityManager entityManager;

    /** Phần WHERE + tham số đã dựng, dùng chung cho đếm, lấy trang và xuất file. */
    public record Criteria(String where, Map<String, Object> params) {
    }

    /**
     * @param warehouseIds        nhánh kho đã chọn (gồm nút con); {@code null} = không lọc theo kho
     * @param keywordWarehouseIds nút kho có tên (chính nó hoặc cấp trên) khớp từ khoá
     * @param excludedWarehouseIds kho của các Bộ/Ngành — màn của Cục không hiện (D8 23/10: sổ kho chứa cả hàng Bộ)
     */
    public Criteria criteria(StockInventoryFilterRequest filter, Collection<Long> warehouseIds,
                             Collection<Long> keywordWarehouseIds, Collection<Long> excludedWarehouseIds) {
        Map<String, Object> params = new LinkedHashMap<>();
        StringBuilder where = new StringBuilder(FROM);
        if (excludedWarehouseIds != null && !excludedWarehouseIds.isEmpty()) {
            where.append(" AND NOT ").append(in(COL_WAREHOUSE_ID, excludedWarehouseIds, "ministryWarehouses", params));
        }
        if (warehouseIds != null) {
            where.append(" AND ").append(in(COL_WAREHOUSE_ID, warehouseIds, "warehouses", params));
        }
        if (filter.getGoodsIds() != null && !filter.getGoodsIds().isEmpty()) {
            where.append(" AND ").append(in("si.GOODS_ID", filter.getGoodsIds(), "goods", params));
        }
        if (filter.getKeyword() != null && !filter.getKeyword().isBlank()) {
            String like = " LIKE :keyword ESCAPE '\\'";
            where.append(" AND (UPPER(gc.CATEGORY_NAME)").append(like)
                    .append(" OR UPPER(g.GOODS_CODE)").append(like)
                    .append(" OR UPPER(g.GOODS_NAME)").append(like)
                    .append(" OR UPPER(COALESCE(uom.NAME, g.UOM))").append(like)
                    .append(" OR TO_CHAR(COALESCE(si.TOTAL_QTY, 0))").append(like)
                    .append(" OR TO_CHAR(COALESCE(si.TOTAL_QTY, 0) - COALESCE(si.HOLD_QTY, 0))").append(like)
                    .append(" OR TO_CHAR(COALESCE(si.HOLD_QTY, 0))").append(like)
                    .append(" OR ").append(in(COL_WAREHOUSE_ID, keywordWarehouseIds, "keywordWarehouses", params))
                    .append(")");
            params.put("keyword", likePattern(filter.getKeyword()));
        }
        return new Criteria(where.toString(), params);
    }

    public long count(Criteria criteria) {
        return ((Number) query("SELECT COUNT(*) " + criteria.where(), criteria.params()).getSingleResult()).longValue();
    }

    /** Sắp xếp mặc định tạo mới nhất trước, khoá phụ ID để lật trang không trùng/mất dòng. */
    @SuppressWarnings("unchecked")
    public List<Object[]> search(Criteria criteria, int offset, int size) {
        return query(SELECT + criteria.where()
                + " ORDER BY si.CREATED_AT DESC NULLS LAST, si.STOCK_INVENTORY_ID DESC", criteria.params())
                .setFirstResult(offset).setMaxResults(size).getResultList();
    }

    /** Một dòng tồn theo ID — rỗng nếu không có hoặc nằm ngoài phạm vi dữ liệu của người gọi. */
    @SuppressWarnings("unchecked")
    public List<Object[]> byId(Long id) {
        return query(SELECT + FROM + " AND si.STOCK_INVENTORY_ID = :id", Map.of("id", id)).getResultList();
    }

    public long countSerials(Long stockInventoryId) {
        return ((Number) query("SELECT COUNT(*) " + SERIAL_FROM, Map.of("id", stockInventoryId))
                .getSingleResult()).longValue();
    }

    /** Một trang serial: [id, serial, bảo hành từ, bảo hành đến, lý do giữ (NULL = không giữ)]. */
    @SuppressWarnings("unchecked")
    public List<Object[]> serials(Long stockInventoryId, int offset, int size) {
        String sql = "SELECT d.STOCK_INVENTORY_DETAIL_ID, d.SERIAL_NO, d.WARRANTY_START_DATE, d.WARRANTY_END_DATE, "
                + HOLD_REASON + SERIAL_FROM + " ORDER BY d.SERIAL_NO, d.STOCK_INVENTORY_DETAIL_ID";
        return query(sql, Map.of("id", stockInventoryId)).setFirstResult(offset).setMaxResults(size).getResultList();
    }

    private static String likePattern(String keyword) {
        String escaped = keyword.trim().toUpperCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /** IN tách theo {@link #IN_CHUNK}; tập rỗng = không khớp dòng nào. */
    private static String in(String column, Collection<Long> ids, String prefix, Map<String, Object> params) {
        if (ids == null || ids.isEmpty()) {
            return "1 = 0";
        }
        List<Long> list = new ArrayList<>(new LinkedHashSet<>(ids));
        List<String> clauses = new ArrayList<>();
        for (int start = 0; start < list.size(); start += IN_CHUNK) {
            String key = prefix + start;
            params.put(key, list.subList(start, Math.min(start + IN_CHUNK, list.size())));
            clauses.add(column + " IN (:" + key + ")");
        }
        return "(" + String.join(" OR ", clauses) + ")";
    }

    private Query query(String sql, Map<String, Object> params) {
        Query query = entityManager.createNativeQuery(sql);
        params.forEach(query::setParameter);
        return query;
    }
}
