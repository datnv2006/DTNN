package com.fis.category.repository.partner;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.fis.category.repository.partner.PartnerNativeQuery.in;
import static com.fis.category.repository.partner.PartnerNativeQuery.rows;

/**
 * Truy vấn chỉ đọc cho 4 API danh mục cung cấp cho Liên danh (hàng, loại hàng, kho, đơn vị tính) và các tra cứu
 * mã/tên dùng chung cho API tồn kho, xuất cấp. Chỉ trả bản ghi {@code STATUS = 1}.
 *
 * <p>ĐVT: {@code GOODS.UOM} lưu mã UNIT ({@code 11}) ⇒ tra tên qua {@code AP_DOMAIN TYPE='UNIT'},
 * không khớp thì giữ nguyên giá trị.</p>
 *
 * @since 22/10/2026
 */
@Repository
@RequiredArgsConstructor
public class PartnerCatalogRepository {

    private final EntityManager entityManager;

    /** [GOODS_ID, GOODS_CODE, GOODS_NAME, mã hàng cha, UOM, tên ĐVT, CATEGORY_CODE, CATEGORY_NAME]. */
    public List<Object[]> goods(String categoryCode) {
        Map<String, Object> params = new LinkedHashMap<>();
        StringBuilder sql = new StringBuilder("""
                SELECT g.GOODS_ID, g.GOODS_CODE, g.GOODS_NAME, p.GOODS_CODE, g.UOM, COALESCE(u.NAME, g.UOM),
                       gc.CATEGORY_CODE, gc.CATEGORY_NAME
                FROM GOODS g
                LEFT JOIN GOODS p ON p.GOODS_ID = g.PARENT_ID
                LEFT JOIN GOODS_CATEGORY gc ON gc.GOODS_CATEGORY_ID = g.GOODS_CATEGORY_ID
                LEFT JOIN AP_DOMAIN u ON u.TYPE = 'UNIT' AND u.CODE = g.UOM
                WHERE g.STATUS = 1
                """);
        if (categoryCode != null && !categoryCode.isBlank()) {
            sql.append(" AND gc.CATEGORY_CODE = :categoryCode");
            params.put("categoryCode", categoryCode.trim());
        }
        sql.append(" ORDER BY g.GOODS_CODE, g.GOODS_ID");
        return rows(entityManager, sql.toString(), params);
    }

    /** [GOODS_CATEGORY_ID, CATEGORY_CODE, CATEGORY_NAME]. */
    public List<Object[]> categories() {
        return rows(entityManager, """
                SELECT GOODS_CATEGORY_ID, CATEGORY_CODE, CATEGORY_NAME FROM GOODS_CATEGORY
                WHERE STATUS = 1 ORDER BY CATEGORY_CODE, GOODS_CATEGORY_ID
                """, Map.of());
    }

    /** [GOODS_CATEGORY_ID, MINISTRY_CODE, tên Bộ/ngành (AP_DOMAIN TYPE=MINISTRY, NULL nếu chưa khai)]. */
    public List<Object[]> ministries() {
        return rows(entityManager, """
                SELECT m.GOODS_CATEGORY_ID, m.MINISTRY_CODE, a.NAME
                FROM GOODS_CATEGORY_MINISTRY m
                LEFT JOIN AP_DOMAIN a ON a.TYPE = 'MINISTRY' AND a.CODE = m.MINISTRY_CODE
                ORDER BY m.GOODS_CATEGORY_ID, m.SORT_ORDER, m.MINISTRY_CODE
                """, Map.of());
    }

    /** [WAREHOUSE_ID, CODE, NAME, WH_LEVEL, PARENT_ID, mã cha, tên cha]. */
    public List<Object[]> warehouses(String whLevel) {
        Map<String, Object> params = new LinkedHashMap<>();
        StringBuilder sql = new StringBuilder("""
                SELECT w.WAREHOUSE_ID, w.CODE, w.NAME, w.WH_LEVEL, w.PARENT_ID, p.CODE, p.NAME
                FROM WAREHOUSE w
                LEFT JOIN WAREHOUSE p ON p.WAREHOUSE_ID = w.PARENT_ID
                WHERE w.STATUS = 1
                """);
        if (whLevel != null && !whLevel.isBlank()) {
            sql.append(" AND w.WH_LEVEL = :whLevel");
            params.put("whLevel", whLevel.trim().toUpperCase(Locale.ROOT));
        }
        sql.append(" ORDER BY w.SORT_ORDER NULLS LAST, w.CODE, w.WAREHOUSE_ID");
        return rows(entityManager, sql.toString(), params);
    }

    /** [ID, TYPE, CODE, NAME, VALUE, DESCRIPTION] của 1 nhóm AP_DOMAIN còn hiệu lực. */
    public List<Object[]> domain(String type) {
        return rows(entityManager, """
                SELECT ID, TYPE, CODE, NAME, VALUE, DESCRIPTION FROM AP_DOMAIN
                WHERE TYPE = :type AND STATUS = 1 ORDER BY CODE, ID
                """, Map.of("type", type));
    }

    /** Cạnh cây kho [WAREHOUSE_ID, PARENT_ID] — mọi trạng thái, để lấy nhánh con của 1 nút. */
    public List<Object[]> warehouseLinks() {
        return rows(entityManager, "SELECT WAREHOUSE_ID, PARENT_ID FROM WAREHOUSE", Map.of());
    }

    /** [WAREHOUSE_ID, CODE] theo mã kho. */
    public List<Object[]> warehouseByCode(String code) {
        return rows(entityManager, "SELECT WAREHOUSE_ID, CODE FROM WAREHOUSE WHERE CODE = :code",
                Map.of("code", code));
    }

    /** [WAREHOUSE_ID, CODE, NAME] theo danh sách ID. */
    public List<Object[]> warehousesById(Collection<Long> ids) {
        Map<String, Object> params = new LinkedHashMap<>();
        return rows(entityManager, "SELECT WAREHOUSE_ID, CODE, NAME FROM WAREHOUSE WHERE "
                + in("WAREHOUSE_ID", ids, "ids", params), params);
    }

    /** [GOODS_ID, GOODS_CODE, GOODS_NAME] theo danh sách ID. */
    public List<Object[]> goodsById(Collection<Long> ids) {
        Map<String, Object> params = new LinkedHashMap<>();
        return rows(entityManager, "SELECT GOODS_ID, GOODS_CODE, GOODS_NAME FROM GOODS WHERE "
                + in("GOODS_ID", ids, "ids", params), params);
    }

    /** [CODE, NAME] của 1 nhóm AP_DOMAIN theo danh sách mã (mọi trạng thái — chỉ để hiện tên). */
    public List<Object[]> domainNames(String type, Collection<String> codes) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("type", type);
        return rows(entityManager, "SELECT CODE, NAME FROM AP_DOMAIN WHERE TYPE = :type AND "
                + in("CODE", codes, "codes", params), params);
    }
}
