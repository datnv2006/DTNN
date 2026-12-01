package com.fis.configengine.repository;

import com.fis.configengine.constants.OpeningBalanceConstants;
import com.fis.configengine.model.response.OpeningBalanceDto.Location;
import com.fis.feed.model.FeedKeyQuery;
import com.fis.feed.service.FeedService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * SQL của màn Số dư khởi tạo. Số dư là dòng {@code STOCK_INVENTORY_DETAIL} có {@code OPENING_QTY} (thiết kế 30/09 —
 * "coi như chứng từ nhập đầu tiên của sổ", KHÔNG có dòng {@code STOCK_MOVEMENT}: Thẻ kiểm kê và API Liên danh đọc
 * {@code OPENING_QTY} như một lô riêng, ghi thêm biến động là đếm hai lần). Dòng tồn cha (kho × hàng) dùng chung
 * {@link StockPostingRepository} với phiếu nhập/xuất. Tham số (mốc, chốt) ở {@code AP_DOMAIN}.
 */
@Repository
public class OpeningBalanceRepository {

    /** Dòng tham số {@code AP_DOMAIN}. */
    public record Param(String value, String updatedBy, LocalDateTime updatedAt) {
    }

    /** Dòng số dư đã lưu. {@code qty} = tồn hiện tại của lô; {@code consumed} = đã có biến động trỏ vào lô. */
    public record OpeningRow(Long id, Long inventoryId, Long warehouseId, Long goodsId, BigDecimal unitPrice,
                             BigDecimal openingQty, BigDecimal qty, BigDecimal usedArea, boolean consumed) {
    }

    /** Mặt hàng: id, mã, tên, ĐVT, tên ĐVT, mã loại hàng. */
    public record GoodsRow(Long id, String code, String name, String uom, String uomName, String categoryCode) {
    }

    @PersistenceContext
    private EntityManager entityManager;

    /** Feed sang Kho dữ liệu dùng chung; ghi SQL thô không phát sự kiện Hibernate nên gọi tường minh. Null (unit test) thì bỏ qua. */
    private FeedService feedService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setFeedService(FeedService feedService) {
        this.feedService = feedService;
    }

    // ── Tham số ────────────────────────────────────────────────────────────────

    /** Khoá các dòng tham số của màn — mọi thao tác ghi đi qua đây trước để lưu và chốt không chạy chồng nhau. */
    public void lockParams() {
        query("SELECT ID FROM AP_DOMAIN WHERE TYPE = :type FOR UPDATE", Map.of("type", OpeningBalanceConstants.PARAM_TYPE))
                .getResultList();
    }

    @SuppressWarnings("unchecked")
    public Optional<Param> param(String code) {
        List<Object[]> rows = query("SELECT VALUE, COALESCE(UPDATED_BY, CREATED_BY), COALESCE(UPDATED_AT, CREATED_AT)"
                + " FROM AP_DOMAIN WHERE TYPE = :type AND CODE = :code AND STATUS = 1",
                Map.of("type", OpeningBalanceConstants.PARAM_TYPE, "code", code)).getResultList();
        return rows.stream().findFirst().map(r -> new Param(r[0] == null ? null : String.valueOf(r[0]).trim(),
                r[1] == null ? null : String.valueOf(r[1]), toDateTime(r[2])));
    }

    /** Ghi giá trị tham số; chưa có dòng thì thêm (STATUS 1). */
    public void saveParam(String code, String name, String value, String user) {
        LocalDateTime now = now();
        int updated = query("UPDATE AP_DOMAIN SET VALUE = :value, STATUS = 1, UPDATED_BY = :user, UPDATED_AT = :now"
                + " WHERE TYPE = :type AND CODE = :code", params("value", value, "user", user, "now", now,
                "type", OpeningBalanceConstants.PARAM_TYPE, "code", code)).executeUpdate();
        if (updated == 0) {
            query("INSERT INTO AP_DOMAIN (ID, TYPE, CODE, NAME, VALUE, STATUS, CREATED_BY, CREATED_AT)"
                    + " VALUES (SEQ_AP_DOMAIN.NEXTVAL, :type, :code, :name, :value, 1, :user, :now)",
                    params("type", OpeningBalanceConstants.PARAM_TYPE, "code", code, "name", name, "value", value,
                            "user", user, "now", now)).executeUpdate();
        }
    }

    // ── Danh mục ───────────────────────────────────────────────────────────────

    /** Nút kho còn hiệu lực từ Điểm kho tới Lô. */
    @SuppressWarnings("unchecked")
    public List<Location> locations() {
        List<Object[]> rows = query("SELECT WAREHOUSE_ID, PARENT_ID, CODE, NAME, WH_LEVEL, USABLE_CAPACITY_AREA FROM WAREHOUSE"
                + " WHERE STATUS = 1 AND WH_LEVEL IN (:levels) ORDER BY SORT_ORDER, CODE",
                Map.of("levels", List.of(OpeningBalanceConstants.LEVEL_SITE, OpeningBalanceConstants.LEVEL_BUILDING,
                        OpeningBalanceConstants.LEVEL_COMPARTMENT, OpeningBalanceConstants.LEVEL_LOT))).getResultList();
        return rows.stream().map(r -> new Location(number(r[0]), number(r[1]), text(r[2]), text(r[3]), text(r[4]),
                decimalOrNull(r[5]))).toList();
    }

    /** Mặt hàng DTQG còn hiệu lực, kèm tên ĐVT ({@code AP_DOMAIN TYPE=UNIT}) và mã loại hàng. */
    @SuppressWarnings("unchecked")
    public List<GoodsRow> goods() {
        List<Object[]> rows = query("SELECT g.GOODS_ID, g.GOODS_CODE, g.GOODS_NAME, g.UOM,"
                + " (SELECT MAX(a.NAME) FROM AP_DOMAIN a WHERE a.TYPE = 'UNIT' AND a.CODE = g.UOM), c.CATEGORY_CODE"
                + " FROM GOODS g LEFT JOIN GOODS_CATEGORY c ON c.GOODS_CATEGORY_ID = g.GOODS_CATEGORY_ID"
                + " WHERE g.STATUS = 1 ORDER BY g.GOODS_CODE", Map.of()).getResultList();
        return rows.stream().map(r -> new GoodsRow(number(r[0]), text(r[1]), text(r[2]), text(r[3]), text(r[4]),
                text(r[5]))).toList();
    }

    // ── Số dư ──────────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    public List<OpeningRow> openingRows() {
        List<Object[]> rows = query("""
                SELECT d.STOCK_INVENTORY_DETAIL_ID, d.STOCK_INVENTORY_ID, i.WAREHOUSE_ID, i.GOODS_ID, d.UNIT_PRICE,
                       d.OPENING_QTY, d.QTY, d.USED_AREA,
                       CASE WHEN d.QTY IS NULL OR d.QTY <> d.OPENING_QTY OR EXISTS (SELECT 1 FROM STOCK_MOVEMENT_DETAIL md
                            WHERE md.STOCK_INVENTORY_DETAIL_ID = d.STOCK_INVENTORY_DETAIL_ID) THEN 1 ELSE 0 END
                FROM STOCK_INVENTORY_DETAIL d JOIN STOCK_INVENTORY i ON i.STOCK_INVENTORY_ID = d.STOCK_INVENTORY_ID
                WHERE d.OPENING_QTY IS NOT NULL ORDER BY d.STOCK_INVENTORY_DETAIL_ID
                """, Map.of()).getResultList();
        return rows.stream().map(r -> new OpeningRow(number(r[0]), number(r[1]), number(r[2]), number(r[3]),
                decimalOrNull(r[4]), decimalOrNull(r[5]), decimalOrNull(r[6]), decimalOrNull(r[7]),
                ((Number) r[8]).intValue() == 1)).toList();
    }

    /** Mặt hàng đang có tồn từ phiếu (không phải số dư khởi tạo) tại mỗi nút kho: nút → danh sách hàng. */
    @SuppressWarnings("unchecked")
    public Map<Long, List<Long>> stockedGoodsByNode() {
        List<Object[]> rows = query("SELECT DISTINCT i.WAREHOUSE_ID, i.GOODS_ID FROM STOCK_INVENTORY_DETAIL d"
                + " JOIN STOCK_INVENTORY i ON i.STOCK_INVENTORY_ID = d.STOCK_INVENTORY_ID"
                + " WHERE d.OPENING_QTY IS NULL AND COALESCE(d.QTY, 0) > 0", Map.of()).getResultList();
        Map<Long, List<Long>> map = new HashMap<>();
        rows.forEach(r -> map.computeIfAbsent(number(r[0]), k -> new java.util.ArrayList<>()).add(number(r[1])));
        return map;
    }

    public Long insertOpening(Long inventoryId, BigDecimal qty, BigDecimal unitPrice, BigDecimal usedArea,
                              LocalDate openingDate, String user) {
        Long id = ((Number) entityManager.createNativeQuery("SELECT SEQ_STOCK_INVENTORY_DETAIL.NEXTVAL FROM DUAL")
                .getSingleResult()).longValue();
        query("INSERT INTO STOCK_INVENTORY_DETAIL (STOCK_INVENTORY_DETAIL_ID, STOCK_INVENTORY_ID, QTY, UNIT_PRICE,"
                        + " GOODS_CONDITION, USED_AREA, OPENING_QTY, OPENING_DATE, CREATED_BY, CREATED_AT)"
                        + " VALUES (:id, :inv, :qty, :price, 'NORMAL', :area, :qty, :openingDate, :user, :now)",
                params("id", id, "inv", inventoryId, "qty", qty, "price", unitPrice, "area", usedArea,
                        "openingDate", openingDate, "user", user, "now", now())).executeUpdate();
        feedDetail(id, false);
        return id;
    }

    /** Sửa dòng chưa phát sinh biến động: tồn của lô = số dư mới. */
    public void updateOpening(Long id, BigDecimal qty, BigDecimal unitPrice, BigDecimal usedArea, String user) {
        query("UPDATE STOCK_INVENTORY_DETAIL SET OPENING_QTY = :qty, QTY = :qty, UNIT_PRICE = :price, USED_AREA = :area,"
                        + " UPDATED_BY = :user, UPDATED_AT = :now WHERE STOCK_INVENTORY_DETAIL_ID = :id",
                params("qty", qty, "price", unitPrice, "area", usedArea, "user", user, "now", now(), "id", id))
                .executeUpdate();
        feedDetail(id, false);
    }

    public void deleteOpening(Long id) {
        int removed = query("DELETE FROM STOCK_INVENTORY_DETAIL WHERE STOCK_INVENTORY_DETAIL_ID = :id AND OPENING_QTY IS NOT NULL",
                Map.of("id", id)).executeUpdate();
        if (removed > 0) {
            feedDetail(id, true);
        }
    }

    /** Mốc khởi tạo chung ⇒ mọi dòng số dư mang cùng {@code OPENING_DATE}. */
    public void applyOpeningDate(LocalDate openingDate, String user) {
        query("UPDATE STOCK_INVENTORY_DETAIL SET OPENING_DATE = :d, UPDATED_BY = :user, UPDATED_AT = :now"
                        + " WHERE OPENING_QTY IS NOT NULL AND (OPENING_DATE IS NULL OR OPENING_DATE <> :d)",
                params("d", openingDate, "user", user, "now", now())).executeUpdate();
        // C2: TRONG transaction không chạy SELECT nào; khoá các dòng số dư được tra SAU commit trong executor feed
        // (superset: mọi dòng số dư; Kho upsert theo khoá nên dòng không đổi chỉ gửi lại cùng nội dung).
        if (feedService != null) {
            feedService.publishTableByQuery(FeedKeyQuery.OPENING_BALANCE_DETAILS, Map.of());
        }
    }

    private void feedDetail(Long id, boolean deleted) {
        if (feedService == null || id == null) {
            return;
        }
        if (deleted) {
            feedService.publishTableDeleted("STOCK_INVENTORY_DETAIL", List.of(id));
        } else {
            feedService.publishTable("STOCK_INVENTORY_DETAIL", List.of(id));
        }
    }

    // ── Tiện ích ───────────────────────────────────────────────────────────────

    /** Tham số NULL thay bằng chữ {@code NULL} (bind NULL không rõ kiểu dễ vỡ trên Oracle) — như StockPostingRepository. */
    private Query query(String sql, Map<String, Object> params) {
        String text = sql;
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            if (entry.getValue() == null) {
                text = text.replaceAll(":" + entry.getKey() + "(?![A-Za-z0-9_])", "NULL");
            }
        }
        Query query = entityManager.createNativeQuery(text);
        params.forEach((key, value) -> {
            if (value != null) {
                query.setParameter(key, value);
            }
        });
        return query;
    }

    private static Map<String, Object> params(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.systemDefault());
    }

    private static LocalDateTime toDateTime(Object value) {
        if (value instanceof Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return value instanceof LocalDateTime dt ? dt : null;
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Long number(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static BigDecimal decimalOrNull(Object value) {
        return value == null ? null : new BigDecimal(value.toString());
    }
}
