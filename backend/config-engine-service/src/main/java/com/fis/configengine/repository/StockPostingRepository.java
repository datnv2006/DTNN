package com.fis.configengine.repository;

import com.fis.datapermission.context.DataScopeContext;
import com.fis.feed.model.FeedKeyQuery;
import com.fis.feed.model.FeedKind;
import com.fis.feed.service.FeedService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SQL ghi sổ kho của chứng từ có tác động kho ({@code DOC_TYPE.STOCK_EFFECT} khác NONE) — bảng {@code STOCK_INVENTORY},
 * {@code STOCK_INVENTORY_DETAIL}, {@code STOCK_MOVEMENT}, {@code STOCK_MOVEMENT_DETAIL}. Không map entity: config-engine
 * chỉ ghi các bảng này ở đúng một luồng (database-design.md §D, §{@code MOVEMENT_STATUS}).
 *
 * <p>Gọi trong transaction của service duyệt chứng từ; dòng tồn khoá bằng {@code FOR UPDATE} để hai phiếu cùng
 * (kho × hàng) không đọc chung một số tồn.</p>
 */
@Repository
public class StockPostingRepository {

    private static final String P_GOODS = "goods";
    private static final String P_VOUCHER = "voucher";
    private static final String P_SERIAL = "serial";
    private static final String P_DELTA = "delta";

    /** Dãy số cố định; câu SQL viết nguyên chữ để không nối chuỗi từ tham số. */
    private enum Sequence {
        INVENTORY("SELECT SEQ_STOCK_INVENTORY.NEXTVAL FROM DUAL"),
        MOVEMENT("SELECT SEQ_STOCK_MOVEMENT.NEXTVAL FROM DUAL"),
        MOVEMENT_DETAIL("SELECT SEQ_STOCK_MOVEMENT_DETAIL.NEXTVAL FROM DUAL"),
        INVENTORY_DETAIL("SELECT SEQ_STOCK_INVENTORY_DETAIL.NEXTVAL FROM DUAL");

        private final String nextValSql;

        Sequence(String nextValSql) {
            this.nextValSql = nextValSql;
        }
    }

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(StockPostingRepository.class);

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Đẩy sang Kho dữ liệu dùng chung (feed Kafka). Ghi bằng SQL thô không phát sự kiện Hibernate nên phải gọi tường minh;
     * {@code required = false}: không có bean (unit test dựng bằng {@code new}) thì bỏ qua.
     */
    private FeedService feedService;

    @Autowired(required = false)
    void setFeedService(FeedService feedService) {
        this.feedService = feedService;
    }

    private static final Pattern WRITE_TARGET =
            Pattern.compile("^\\s*(INSERT\\s+INTO|UPDATE|DELETE\\s+FROM)\\s+(STOCK_[A-Z_]+)", Pattern.CASE_INSENSITIVE);

    /** Dòng tồn đã khoá: [id, TOTAL_QTY, HOLD_QTY]. */
    public record Inventory(Long id, BigDecimal totalQty, BigDecimal holdQty) {
        public BigDecimal available() {
            return totalQty.subtract(holdQty);
        }
    }

    /** Dòng biến động đã ghi cho một phiếu. */
    public record Movement(Long id, Long inventoryId, String type, BigDecimal totalQty, String status) {
    }

    /**
     * Dòng con của một biến động: [id dòng tồn chi tiết, serial, phần biến động có dấu, phần tích lượng kho sử dụng (m²)
     * cộng vào dòng tồn chi tiết — NULL khi phiếu không ghi].
     */
    public record MovementDetail(Long detailId, String serialNo, BigDecimal qty, BigDecimal usedArea) {
        public MovementDetail(Long detailId, String serialNo, BigDecimal qty) {
            this(detailId, serialNo, qty, null);
        }
    }

    /** Lô / serial còn trong kho. */
    public record Detail(Long id, String serialNo, BigDecimal qty, String condition, String importVoucherNo,
                         String exportVoucherNo) {
    }

    /** Lưới GOODS của phiếu xoay ngang — đúng các cột {@code V_DOC_LINE} đọc, số còn ở dạng chuỗi. */
    @SuppressWarnings("unchecked")
    public List<Object[]> goodsLines(Long docHeaderId) {
        return query("""
                SELECT ROW_NO,
                       MAX(CASE WHEN FIELD_KEY = 'GOODS_ID' THEN VALUE END),
                       MAX(CASE WHEN FIELD_KEY = 'WAREHOUSE_ID' THEN VALUE END),
                       MAX(CASE WHEN FIELD_KEY = 'ACTUAL_QTY' THEN VALUE END),
                       MAX(CASE WHEN FIELD_KEY = 'DOC_QTY' THEN VALUE END),
                       MAX(CASE WHEN FIELD_KEY = 'UNIT_PRICE' THEN VALUE END),
                       MAX(CASE WHEN FIELD_KEY = 'SERIAL_NO' THEN VALUE END),
                       MAX(CASE WHEN FIELD_KEY = 'GOODS_NAME' THEN VALUE END)
                FROM DOC_GRID_ATTR
                WHERE DOC_HEADER_ID = :id AND GRID_KEY = 'GOODS'
                GROUP BY ROW_NO ORDER BY ROW_NO
                """, Map.of("id", docHeaderId)).getResultList();
    }

    /** Giá trị trường đầu tiên có dữ liệu trong {@code keys} ở phần đầu phiếu ({@code DOC_ATTR}). */
    @SuppressWarnings("unchecked")
    public Optional<String> headerAttr(Long docHeaderId, List<String> keys) {
        List<Object[]> rows = query("SELECT FIELD_KEY, VALUE FROM DOC_ATTR WHERE DOC_HEADER_ID = :id"
                + " AND FIELD_KEY IN (:keys) AND TRIM(VALUE) IS NOT NULL", Map.of("id", docHeaderId, "keys", keys))
                .getResultList();
        Map<String, String> byKey = new LinkedHashMap<>();
        rows.forEach(row -> byKey.put(String.valueOf(row[0]), String.valueOf(row[1]).trim()));
        return keys.stream().map(byKey::get).filter(value -> value != null && !value.isEmpty()).findFirst();
    }

    @SuppressWarnings("unchecked")
    public Optional<Inventory> lockInventory(Long warehouseId, Long goodsId) {
        List<Object[]> rows = query("SELECT STOCK_INVENTORY_ID, COALESCE(TOTAL_QTY, 0), COALESCE(HOLD_QTY, 0)"
                        + " FROM STOCK_INVENTORY WHERE WAREHOUSE_ID = :wh AND GOODS_ID = :goods FOR UPDATE",
                Map.of("wh", warehouseId, P_GOODS, goodsId)).getResultList();
        return rows.stream().findFirst().map(StockPostingRepository::toInventory);
    }

    @SuppressWarnings("unchecked")
    public Inventory lockInventory(Long inventoryId) {
        List<Object[]> rows = query("SELECT STOCK_INVENTORY_ID, COALESCE(TOTAL_QTY, 0), COALESCE(HOLD_QTY, 0)"
                + " FROM STOCK_INVENTORY WHERE STOCK_INVENTORY_ID = :id FOR UPDATE", Map.of("id", inventoryId))
                .getResultList();
        return toInventory(rows.getFirst());
    }

    public Inventory createInventory(Long warehouseId, Long goodsId, String user) {
        Long id = nextId(Sequence.INVENTORY);
        update("INSERT INTO STOCK_INVENTORY (STOCK_INVENTORY_ID, GOODS_ID, WAREHOUSE_ID, TOTAL_QTY, HOLD_QTY,"
                        + " CREATED_BY, CREATED_AT) VALUES (:id, :goods, :wh, 0, 0, :user, :now)",
                params("id", id, P_GOODS, goodsId, "wh", warehouseId, "user", user, "now", LocalDateTime.now(ZoneId.systemDefault())));
        return new Inventory(id, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    public void saveQuantities(Long inventoryId, BigDecimal total, BigDecimal hold, String user) {
        update("UPDATE STOCK_INVENTORY SET TOTAL_QTY = :total, HOLD_QTY = :hold, UPDATED_BY = :user,"
                        + " UPDATED_AT = :now WHERE STOCK_INVENTORY_ID = :id",
                params("total", total, "hold", hold, "user", user, "now", LocalDateTime.now(ZoneId.systemDefault()), "id", inventoryId));
    }

    @SuppressWarnings("unchecked")
    public List<Movement> movementsOfVoucher(Long voucherId) {
        List<Object[]> rows = query("SELECT MOVEMENT_ID, STOCK_INVENTORY_ID, MOVEMENT_TYPE, TOTAL_QTY, MOVEMENT_STATUS"
                + " FROM STOCK_MOVEMENT WHERE VOUCHER_ID = :id ORDER BY MOVEMENT_ID", Map.of("id", voucherId))
                .getResultList();
        return rows.stream().map(r -> new Movement(number(r[0]), number(r[1]), String.valueOf(r[2]),
                decimal(r[3]), String.valueOf(r[4]))).toList();
    }

    /**
     * Ghi một dòng biến động. Lệnh / Quyết định suy qua {@code DOC_CROSS_REF} của phiếu (khỏi join 2 chặng khi tra).
     *
     * @param balanceAfter NULL khi chưa cộng/trừ kho (HOLD)
     */
    public Long insertMovement(NewMovement m) {
        Long id = nextId(Sequence.MOVEMENT);
        update("""
                INSERT INTO STOCK_MOVEMENT (MOVEMENT_ID, STOCK_INVENTORY_ID, MOVEMENT_TYPE, TOTAL_QTY, BALANCE_AFTER,
                    WAREHOUSE_ID, GOODS_ID, METHOD, VOUCHER_ID, ORDER_ID, DECISION_ID, FROM_MOVEMENT_ID, APPROVED_AT,
                    MOVEMENT_DATE, MOVEMENT_STATUS, CREATED_BY, CREATED_AT)
                VALUES (:id, :inv, :type, :qty, :balance, :wh, :goods, :method, :voucher,
                    (SELECT MIN(LINK_DOC_HEADER_ID) FROM DOC_CROSS_REF WHERE DOC_HEADER_ID = :voucher AND LINK_TYPE = 'ORDER'),
                    (SELECT MIN(LINK_DOC_HEADER_ID) FROM DOC_CROSS_REF WHERE DOC_HEADER_ID = :voucher AND LINK_TYPE = 'DECISION'),
                    :fromMovement, :approvedAt, :movementDate, :status, :user, :now)
                """, params("id", id, "inv", m.inventoryId(), "type", m.type(), "qty", m.totalQty(),
                "balance", m.balanceAfter(), "wh", m.warehouseId(), P_GOODS, m.goodsId(), "method", m.method(),
                P_VOUCHER, m.voucherId(), "fromMovement", m.fromMovementId(), "approvedAt", m.approvedAt(),
                "movementDate", m.movementDate(), "status", m.status(), "user", m.user(), "now", LocalDateTime.now(ZoneId.systemDefault())));
        return id;
    }

    /** Tham số {@link #insertMovement}. */
    public record NewMovement(Long inventoryId, String type, BigDecimal totalQty, BigDecimal balanceAfter,
                              Long warehouseId, Long goodsId, String method, Long voucherId, Long fromMovementId,
                              LocalDateTime approvedAt, LocalDate movementDate, String status, String user) {
    }

    /** Ngoại lệ duy nhất của APPEND-ONLY: HOLD → APPROVED, kèm số dư sau biến động và ngày ghi sổ. */
    public void approveMovement(Long movementId, BigDecimal balanceAfter, LocalDateTime approvedAt,
                                LocalDate movementDate, String user) {
        update("UPDATE STOCK_MOVEMENT SET MOVEMENT_STATUS = 'APPROVED', BALANCE_AFTER = :balance,"
                        + " APPROVED_AT = :approvedAt, MOVEMENT_DATE = :date, UPDATED_BY = :user, UPDATED_AT = :now"
                        + " WHERE MOVEMENT_ID = :id",
                params("balance", balanceAfter, "approvedAt", approvedAt, "date", movementDate,
                        "user", user, "now", LocalDateTime.now(ZoneId.systemDefault()), "id", movementId));
    }

    /** HOLD/APPROVED → CANCEL; dòng rời chuỗi số dư nên {@code BALANCE_AFTER} về NULL. */
    public void cancelMovement(Long movementId, String user) {
        update("UPDATE STOCK_MOVEMENT SET MOVEMENT_STATUS = 'CANCEL', BALANCE_AFTER = NULL, UPDATED_BY = :user,"
                + " UPDATED_AT = :now WHERE MOVEMENT_ID = :id",
                params("user", user, "now", LocalDateTime.now(ZoneId.systemDefault()), "id", movementId));
    }

    /**
     * Dòng APPROVED bị hủy rời chuỗi ⇒ số dư các dòng APPROVED ghi sổ SAU nó cộng {@code delta}. "Sau" theo thứ tự
     * GHI SỔ ({@code APPROVED_AT}, rồi ID) — không theo ID: dòng xuất nhận ID lúc giữ hàng nhưng ghi sổ lúc duyệt.
     * Gọi TRƯỚC khi đổi trạng thái dòng bị hủy (vẫn đọc được {@code APPROVED_AT} của nó).
     */
    public void shiftLaterBalances(Long inventoryId, Long cancelledMovementId, BigDecimal delta) {
        query("""
                UPDATE STOCK_MOVEMENT m SET BALANCE_AFTER = BALANCE_AFTER + :delta
                WHERE m.STOCK_INVENTORY_ID = :inv AND m.MOVEMENT_STATUS = 'APPROVED' AND m.BALANCE_AFTER IS NOT NULL
                  AND m.MOVEMENT_ID <> :cancelled
                  AND (m.APPROVED_AT > (SELECT c.APPROVED_AT FROM STOCK_MOVEMENT c WHERE c.MOVEMENT_ID = :cancelled)
                       OR (m.APPROVED_AT = (SELECT c.APPROVED_AT FROM STOCK_MOVEMENT c WHERE c.MOVEMENT_ID = :cancelled)
                           AND m.MOVEMENT_ID > :cancelled))
                """, params(P_DELTA, delta, "inv", inventoryId, "cancelled", cancelledMovementId)).executeUpdate();
        // C2: TRONG transaction chỉ ghi nhận câu chọn khoá + tham số; câu SELECT chạy SAU commit trong executor feed.
        // Dòng bị huỷ giữ APPROVED_AT (chỉ BALANCE_AFTER về NULL) nên cùng điều kiện vẫn tìm đúng các dòng ghi sổ sau nó.
        if (feedService != null && inventoryId != null && cancelledMovementId != null) {
            feedService.publishTableByQuery(FeedKeyQuery.LATER_APPROVED_MOVEMENTS,
                    Map.of("inv", inventoryId, "cancelled", cancelledMovementId));
        }
    }

    /**
     * @param unitPrice đơn giá của phần biến động tại lúc giao dịch (D8 23/10): nhập = giá lô, xuất = đơn giá dòng phiếu
     *                  xuất; NULL khi phiếu không ghi giá
     */
    public void insertMovementDetail(Long movementId, Long detailId, String serialNo, BigDecimal qty, BigDecimal unitPrice,
                                     String user) {
        insertMovementDetail(movementId, new MovementDetail(detailId, serialNo, qty), unitPrice, user);
    }

    /** Như trên, kèm phần tích lượng kho sử dụng ({@code USED_AREA}) của dòng con — chỉ phiếu nhập vật tư ghi. */
    public void insertMovementDetail(Long movementId, MovementDetail detail, BigDecimal unitPrice, String user) {
        update("INSERT INTO STOCK_MOVEMENT_DETAIL (MOVEMENT_DETAIL_ID, MOVEMENT_ID, STOCK_INVENTORY_DETAIL_ID,"
                        + " SERIAL_NO, QTY, UNIT_PRICE, USED_AREA, CREATED_BY, CREATED_AT)"
                        + " VALUES (:id, :movement, :detail, :serial, :qty, :price, :area, :user, :now)",
                params("id", nextId(Sequence.MOVEMENT_DETAIL), "movement", movementId, "detail", detail.detailId(),
                        P_SERIAL, detail.serialNo(), "qty", detail.qty(), "price", unitPrice,
                        "area", detail.usedArea(), "user", user, "now", LocalDateTime.now(ZoneId.systemDefault())));
    }

    /** Đơn giá trên dòng hàng (lưới GOODS) của phiếu cho mặt hàng của dòng tồn — dòng đầu khớp; null nếu không ghi. */
    @SuppressWarnings("unchecked")
    public BigDecimal voucherUnitPrice(Long voucherId, Long inventoryId) {
        List<Object> rows = query("SELECT MAX(TO_CHAR(p.VALUE)) FROM DOC_GRID_ATTR p WHERE p.DOC_HEADER_ID = :voucher"
                + " AND p.GRID_KEY = 'GOODS' AND p.FIELD_KEY = 'UNIT_PRICE' AND p.ROW_NO = (SELECT MIN(k.ROW_NO)"
                + " FROM DOC_GRID_ATTR k WHERE k.DOC_HEADER_ID = :voucher AND k.GRID_KEY = 'GOODS' AND k.FIELD_KEY = 'GOODS_ID'"
                + " AND TO_CHAR(k.VALUE) = (SELECT TO_CHAR(i.GOODS_ID) FROM STOCK_INVENTORY i"
                + " WHERE i.STOCK_INVENTORY_ID = :inv))", Map.of(P_VOUCHER, voucherId, "inv", inventoryId)).getResultList();
        return rows.isEmpty() ? null : decimalOrNull(rows.get(0));
    }

    @SuppressWarnings("unchecked")
    public List<MovementDetail> movementDetails(Long movementId) {
        List<Object[]> rows = query("SELECT STOCK_INVENTORY_DETAIL_ID, SERIAL_NO, QTY, USED_AREA FROM STOCK_MOVEMENT_DETAIL"
                + " WHERE MOVEMENT_ID = :id ORDER BY MOVEMENT_DETAIL_ID", Map.of("id", movementId)).getResultList();
        return rows.stream().map(r -> new MovementDetail(number(r[0]), r[1] == null ? null : String.valueOf(r[1]),
                decimal(r[2]), r[3] == null ? null : decimal(r[3]))).toList();
    }

    /**
     * Dòng chi tiết của một serial thuộc dòng tồn (kể cả đang đi bảo hành). {@code freeOnly} = chưa bị dòng HOLD
     * nào khác giữ.
     */
    @SuppressWarnings("unchecked")
    public Optional<Detail> serialDetail(Long inventoryId, String serialNo, boolean freeOnly) {
        String free = freeOnly ? " AND NOT EXISTS (SELECT 1 FROM STOCK_MOVEMENT_DETAIL md JOIN STOCK_MOVEMENT m"
                + " ON m.MOVEMENT_ID = md.MOVEMENT_ID WHERE md.STOCK_INVENTORY_DETAIL_ID = d.STOCK_INVENTORY_DETAIL_ID"
                + " AND m.MOVEMENT_STATUS = 'HOLD')" : "";
        List<Object[]> rows = query(DETAIL_SELECT + " WHERE d.STOCK_INVENTORY_ID = :inv AND d.SERIAL_NO = :serial"
                + free, Map.of("inv", inventoryId, P_SERIAL, serialNo)).getResultList();
        return rows.stream().findFirst().map(StockPostingRepository::toDetail);
    }

    @SuppressWarnings("unchecked")
    public Optional<Detail> detailById(Long detailId) {
        if (detailId == null) {
            return Optional.empty();
        }
        List<Object[]> rows = query(DETAIL_SELECT + " WHERE d.STOCK_INVENTORY_DETAIL_ID = :id", Map.of("id", detailId))
                .getResultList();
        return rows.stream().findFirst().map(StockPostingRepository::toDetail);
    }

    /** Lô hàng rời (không serial) còn trong kho, lô nhập trước xuất trước. */
    @SuppressWarnings("unchecked")
    public List<Detail> lots(Long inventoryId) {
        List<Object[]> rows = query(DETAIL_SELECT + " WHERE d.STOCK_INVENTORY_ID = :inv AND d.SERIAL_NO IS NULL"
                + " AND COALESCE(d.QTY, 0) > 0 ORDER BY d.STOCK_INVENTORY_DETAIL_ID", Map.of("inv", inventoryId))
                .getResultList();
        return rows.stream().map(StockPostingRepository::toDetail).toList();
    }

    /** Ngày bảo hành của một dòng tồn: NULL từng ngày khi chứng từ không ghi hoặc không đọc được. */
    public record Warranty(LocalDate start, LocalDate end) {
        public static final Warranty NONE = new Warranty(null, null);
    }

    /**
     * Một dòng lưới serial (Nhập hàng vào kho theo serial): số serial + "Bảo hành từ/đến ngày" + số lượng của serial
     * (serial thiết bị = 1; serial lô = "Số lượng trong lô").
     */
    public record SerialRow(String serialNo, Warranty warranty, BigDecimal qty) {
        public SerialRow(String serialNo, Warranty warranty) {
            this(serialNo, warranty, BigDecimal.ONE);
        }
    }

    private static final String SERIAL_ROWS_SELECT = "SELECT ROW_NO,"
            + " MAX(CASE WHEN FIELD_KEY = 'SERIAL_NO' THEN TRIM(VALUE) END),"
            + " MAX(CASE WHEN FIELD_KEY = 'WARRANTY_START_DATE' THEN VALUE END),"
            + " MAX(CASE WHEN FIELD_KEY = 'WARRANTY_END_DATE' THEN VALUE END),"
            + " MAX(CASE WHEN FIELD_KEY = :qtyKey THEN TRIM(VALUE) END)"
            + " FROM DOC_GRID_ATTR WHERE DOC_HEADER_ID = :id AND GRID_KEY = :grid GROUP BY ROW_NO ORDER BY ROW_NO";

    /** Lưới {@code SERIAL} (serial thiết bị) của chứng từ theo đúng thứ tự dòng, bỏ dòng trống serial. */
    public List<SerialRow> serialGridRows(Long docHeaderId) {
        return serialGridRows(docHeaderId, "SERIAL", null);
    }

    /**
     * Lưới serial {@code gridKey} theo thứ tự dòng, bỏ dòng trống serial. {@code qtyKey} = cột số lượng của serial (lưới
     * lô); null hoặc ô trống ⇒ 1. Số lượng không đọc được ⇒ 0 (để phép so tổng báo lệch thay vì đoán).
     */
    @SuppressWarnings("unchecked")
    public List<SerialRow> serialGridRows(Long docHeaderId, String gridKey, String qtyKey) {
        List<Object[]> rows = query(SERIAL_ROWS_SELECT, params("id", docHeaderId, "grid", gridKey,
                "qtyKey", qtyKey == null ? "-" : qtyKey)).getResultList();
        return rows.stream()
                .filter(r -> r[1] != null && !String.valueOf(r[1]).isBlank())
                .map(r -> new SerialRow(String.valueOf(r[1]).trim(), new Warranty(dateOrNull(r[2]), dateOrNull(r[3])),
                        qtyKey == null ? BigDecimal.ONE : qtyOrZero(r[4])))
                .toList();
    }

    private static BigDecimal qtyOrZero(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    /** Giá trị 1 khoá đầu form ({@code DOC_ATTR}) của chứng từ; không có ⇒ null. */
    @SuppressWarnings("unchecked")
    public String docAttr(Long docHeaderId, String fieldKey) {
        List<Object> rows = query("SELECT MAX(VALUE) FROM DOC_ATTR WHERE DOC_HEADER_ID = :id AND FIELD_KEY = :key",
                Map.of("id", docHeaderId, "key", fieldKey)).getResultList();
        Object v = rows.isEmpty() ? null : rows.getFirst();
        return v == null || String.valueOf(v).isBlank() ? null : String.valueOf(v).trim();
    }

    /**
     * Ngày bảo hành khai ở chứng từ Nhập hàng vào kho (lưới SERIAL) trỏ về phiếu nhập {@code importDocNo} qua
     * {@code VOUCHER_NO} — chứng từ còn hiệu lực mới nhất. Có serial thì lấy đúng dòng serial đó; dòng lô (không serial)
     * lấy dòng đầu. Không có ⇒ {@link Warranty#NONE}.
     */
    @SuppressWarnings("unchecked")
    public Warranty registeredWarranty(String importDocNo, String serialNo) {
        if (importDocNo == null || importDocNo.isBlank()) {
            return Warranty.NONE;
        }
        List<Number> docs = query("SELECT h.DOC_HEADER_ID FROM DOC_HEADER h WHERE h.VOUCHER_NO = :no"
                + " AND COALESCE(h.STATUS, 1) = 1 AND EXISTS (SELECT 1 FROM DOC_GRID_ATTR a"
                + " WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID AND a.GRID_KEY IN ('SERIAL', 'SERIAL_LOT'))"
                + " ORDER BY h.DOC_HEADER_ID DESC",
                Map.of("no", importDocNo.trim())).getResultList();
        if (docs.isEmpty()) {
            return Warranty.NONE;
        }
        long docId = docs.getFirst().longValue();
        // Kiểu 1 (lô) ghi bảo hành ở lưới SERIAL_LOT; kiểu 2/3 ở lưới SERIAL
        List<SerialRow> rows = "1".equals(docAttr(docId, "SERIAL_TYPE"))
                ? serialGridRows(docId, "SERIAL_LOT", "LOT_QTY") : serialGridRows(docId);
        return rows.stream()
                .filter(r -> serialNo == null || r.serialNo().equals(serialNo.trim()))
                .findFirst().map(SerialRow::warranty).orElse(Warranty.NONE);
    }

    public void updateWarranty(Long detailId, Warranty warranty, String user) {
        update("UPDATE STOCK_INVENTORY_DETAIL SET WARRANTY_START_DATE = :warrantyStart, WARRANTY_END_DATE = :warrantyEnd,"
                        + " UPDATED_BY = :user, UPDATED_AT = :now WHERE STOCK_INVENTORY_DETAIL_ID = :id",
                params("warrantyStart", warranty.start(), "warrantyEnd", warranty.end(), "user", user,
                        "now", LocalDateTime.now(ZoneId.systemDefault()), "id", detailId));
    }

    /** Ngày lưu dạng chuỗi ({@code yyyy-MM-dd[...]} hoặc {@code dd/MM/yyyy}); rỗng / không đọc được ⇒ null. */
    static LocalDate dateOrNull(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        try {
            if (text.length() >= 10 && text.charAt(4) == '-') {
                return LocalDate.parse(text.substring(0, 10));
            }
            if (text.length() >= 10 && text.charAt(2) == '/') {
                return LocalDate.parse(text.substring(0, 10), DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            }
        } catch (DateTimeException e) {
            // Ngày bảo hành sai định dạng: bỏ qua, để NULL
        }
        return null;
    }

    public Long insertDetail(Long inventoryId, String serialNo, BigDecimal qty, BigDecimal unitPrice,
                             String importVoucherNo, Warranty warranty, String user) {
        return insertDetail(new NewDetail(inventoryId, serialNo, qty, unitPrice, importVoucherNo, warranty, null), user);
    }

    /** Dòng tồn chi tiết sắp tạo; {@code usedArea} = tích lượng kho sử dụng (m²) — {@code USED_AREA}, NULL khi phiếu không ghi. */
    public record NewDetail(Long inventoryId, String serialNo, BigDecimal qty, BigDecimal unitPrice,
                            String importVoucherNo, Warranty warranty, BigDecimal usedArea) {
    }

    /** Như trên, kèm tích lượng kho sử dụng (m²) của dòng ({@link NewDetail#usedArea()}). */
    public Long insertDetail(NewDetail d, String user) {
        Long id = nextId(Sequence.INVENTORY_DETAIL);
        insertDetailRow(new DetailRow(id, d.inventoryId(), d.serialNo(), d.qty(), d.unitPrice(), d.importVoucherNo(),
                d.warranty(), d.usedArea()), user);
        return id;
    }

    /** Một dòng STOCK_INVENTORY_DETAIL sắp ghi. */
    private record DetailRow(Long id, Long inventoryId, String serialNo, BigDecimal qty, BigDecimal unitPrice,
                             String importVoucherNo, Warranty warranty, BigDecimal usedArea) {
    }

    /**
     * Cộng (hoặc trừ, {@code delta} âm) tích lượng kho sử dụng của một dòng tồn chi tiết — serial về kho sau bảo hành
     * bằng phiếu nhập có ghi tích lượng, và hủy phiếu đó. Về 0 thì để NULL như dòng chưa từng ghi.
     */
    public void addDetailArea(Long detailId, BigDecimal delta, String user) {
        if (detailId == null || delta == null || delta.signum() == 0) {
            return;
        }
        update("UPDATE STOCK_INVENTORY_DETAIL SET USED_AREA = NULLIF(COALESCE(USED_AREA, 0) + :delta, 0),"
                        + " UPDATED_BY = :user, UPDATED_AT = :now WHERE STOCK_INVENTORY_DETAIL_ID = :id",
                params(P_DELTA, delta, "user", user, "now", LocalDateTime.now(ZoneId.systemDefault()), "id", detailId));
    }

    private void insertDetailRow(DetailRow row, String user) {
        update("INSERT INTO STOCK_INVENTORY_DETAIL (STOCK_INVENTORY_DETAIL_ID, STOCK_INVENTORY_ID, SERIAL_NO, QTY,"
                        + " UNIT_PRICE, IMPORT_VOUCHER_NO, GOODS_CONDITION, WARRANTY_START_DATE, WARRANTY_END_DATE,"
                        + " USED_AREA, CREATED_BY, CREATED_AT)"
                        + " VALUES (:id, :inv, :serial, :qty, :price, :voucher, 'NORMAL', :warrantyStart, :warrantyEnd,"
                        + " :area, :user, :now)",
                params("id", row.id(), "inv", row.inventoryId(), P_SERIAL, row.serialNo(), "qty", row.qty(),
                        "price", row.unitPrice(), P_VOUCHER, row.importVoucherNo(),
                        "warrantyStart", row.warranty().start(), "warrantyEnd", row.warranty().end(),
                        "area", row.usedArea(), "user", user, "now", LocalDateTime.now(ZoneId.systemDefault())));
    }

    /**
     * Dựng lại dòng chi tiết đã bị xoá lúc xuất (hoàn tác/hủy phiếu xuất) với ĐÚNG ID cũ — lịch sử
     * {@code STOCK_MOVEMENT_DETAIL} trỏ ID đó mới còn nối được về lần nhập gốc (tồn theo lô tại ngày T, API Liên danh).
     * Số phiếu nhập, đơn giá lấy lại từ biến động nhập gốc; ngày bảo hành từ chứng từ Nhập hàng vào kho của phiếu đó
     * ({@link #registeredWarranty}). {@code detailId} NULL thì cấp ID mới như {@link #insertDetail}.
     */
    public Long restoreDetail(Long detailId, Long inventoryId, String serialNo, BigDecimal qty, String user) {
        if (detailId == null) {
            return insertDetail(inventoryId, serialNo, qty, null, null, Warranty.NONE, user);
        }
        // Tra bỏ phân quyền dữ liệu: người hủy không thấy phiếu nhập gốc thì vẫn phải khôi phục đúng số phiếu (undoReceive
        // dựa vào IMPORT_VOUCHER_NO để phân biệt serial nhập mới với serial về từ bảo hành).
        @SuppressWarnings("unchecked")
        List<Object[]> origin = DataScopeContext.runUnscoped(() -> query("SELECT h.DOC_NO, (SELECT MAX(TO_CHAR(p.VALUE))"
                + " FROM DOC_GRID_ATTR p WHERE p.DOC_HEADER_ID = m.VOUCHER_ID AND p.GRID_KEY = 'GOODS'"
                + " AND p.FIELD_KEY = 'UNIT_PRICE' AND p.ROW_NO = (SELECT MIN(k.ROW_NO) FROM DOC_GRID_ATTR k"
                + " WHERE k.DOC_HEADER_ID = m.VOUCHER_ID AND k.GRID_KEY = 'GOODS' AND k.FIELD_KEY = 'GOODS_ID'"
                + " AND TO_CHAR(k.VALUE) = TO_CHAR(m.GOODS_ID))), md.USED_AREA FROM STOCK_MOVEMENT_DETAIL md"
                + " JOIN STOCK_MOVEMENT m ON m.MOVEMENT_ID = md.MOVEMENT_ID JOIN DOC_HEADER h ON h.DOC_HEADER_ID = m.VOUCHER_ID"
                + " WHERE md.STOCK_INVENTORY_DETAIL_ID = :id AND m.MOVEMENT_TYPE = 'IMPORT' AND md.QTY > 0"
                + " ORDER BY m.MOVEMENT_ID", Map.of("id", detailId)).getResultList());
        String voucher = origin.isEmpty() || origin.get(0)[0] == null ? null : String.valueOf(origin.get(0)[0]);
        BigDecimal price = origin.isEmpty() ? null : decimalOrNull(origin.get(0)[1]);
        // Tích lượng kho sử dụng: lấy lại phần lần nhập gốc đã cộng cho dòng này (xuất không trừ tích lượng)
        BigDecimal area = origin.isEmpty() ? null : decimalOrNull(origin.get(0)[2]);
        Warranty warranty = DataScopeContext.runUnscoped(() -> registeredWarranty(voucher, serialNo));
        insertDetailRow(new DetailRow(detailId, inventoryId, serialNo, qty, price, voucher, warranty, area), user);
        return detailId;
    }

    /**
     * Lô hết hàng sau khi xuất: lô SỐ DƯ KHỞI TẠO giữ dòng với SL 0 — còn {@code OPENING_QTY}/đơn giá/hạn để dựng tồn tại
     * ngày quá khứ và để hoàn tác khôi phục nguyên vẹn; lô khác xoá như cũ.
     */
    public void releaseLot(Long detailId, String user) {
        int kept = query("UPDATE STOCK_INVENTORY_DETAIL SET QTY = 0, UPDATED_BY = :user, UPDATED_AT = :now"
                + " WHERE STOCK_INVENTORY_DETAIL_ID = :id AND OPENING_QTY IS NOT NULL",
                params("user", user, "now", LocalDateTime.now(ZoneId.systemDefault()), "id", detailId)).executeUpdate();
        if (kept == 0) {
            deleteDetail(detailId);
        } else if (feedWanted("STOCK_INVENTORY_DETAIL")) {
            feedService.publishTable("STOCK_INVENTORY_DETAIL", List.of(detailId));
        }
    }

    private static BigDecimal decimalOrNull(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(value).trim().replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public void setDetailQty(Long detailId, BigDecimal qty, String user) {
        update("UPDATE STOCK_INVENTORY_DETAIL SET QTY = :qty, UPDATED_BY = :user, UPDATED_AT = :now"
                + " WHERE STOCK_INVENTORY_DETAIL_ID = :id", params("qty", qty, "user", user, "now", LocalDateTime.now(ZoneId.systemDefault()),
                "id", detailId));
    }

    /** Đổi tình trạng serial: đi bảo hành/sửa chữa ({@code OUT_FOR_SERVICE}) hoặc về kho ({@code NORMAL}). */
    public void setDetailCondition(Long detailId, String condition, String exportVoucherNo, int serviceCountDelta,
                                   String user) {
        update("UPDATE STOCK_INVENTORY_DETAIL SET GOODS_CONDITION = :condition, EXPORT_VOUCHER_NO = :voucher,"
                        + " SERVICE_COUNT = COALESCE(SERVICE_COUNT, 0) + :delta, UPDATED_BY = :user, UPDATED_AT = :now"
                        + " WHERE STOCK_INVENTORY_DETAIL_ID = :id",
                params("condition", condition, P_VOUCHER, exportVoucherNo, P_DELTA, serviceCountDelta, "user", user,
                        "now", LocalDateTime.now(ZoneId.systemDefault()), "id", detailId));
    }

    /** Hàng quản lý theo serial ({@code GOODS.MANAGE_SERIAL = 1}, BA chốt 12/10). */
    @SuppressWarnings("unchecked")
    public boolean isSerialManaged(Long goodsId) {
        List<Number> rows = query("SELECT COALESCE(MANAGE_SERIAL, 0) FROM GOODS WHERE GOODS_ID = :id",
                Map.of("id", goodsId)).getResultList();
        return !rows.isEmpty() && rows.getFirst() != null && rows.getFirst().intValue() == 1;
    }

    /** Loại chứng từ có lưới {@code SERIAL} khai cột {@code SERIAL_NO} (Nhập/Xuất hàng theo serial)? */
    @SuppressWarnings("unchecked")
    public boolean hasSerialGrid(String docTypeCode) {
        if (docTypeCode == null) {
            return false;
        }
        List<Number> rows = query("SELECT COUNT(*) FROM DOC_TYPE_FIELD f JOIN DOC_TYPE t ON t.DOC_TYPE_ID = f.DOC_TYPE_ID"
                + " WHERE UPPER(t.DOC_TYPE_CODE) = UPPER(:code) AND f.GRID_KEY = 'SERIAL' AND f.FIELD_KEY = 'SERIAL_NO'"
                + " AND COALESCE(f.STATUS, 1) = 1", Map.of("code", docTypeCode.trim())).getResultList();
        return !rows.isEmpty() && rows.getFirst() != null && rows.getFirst().intValue() > 0;
    }

    /** Dòng tồn chi tiết có nằm trong biến động nào khác {@code movementId} (đã từng xuất / giữ) không. */
    @SuppressWarnings("unchecked")
    public boolean detailUsedElsewhere(Long detailId, Long movementId) {
        List<Number> rows = query("SELECT COUNT(*) FROM STOCK_MOVEMENT_DETAIL WHERE STOCK_INVENTORY_DETAIL_ID = :detail"
                + " AND MOVEMENT_ID <> :movement", Map.of("detail", detailId, "movement", movementId)).getResultList();
        return !rows.isEmpty() && rows.getFirst() != null && rows.getFirst().intValue() > 0;
    }

    /** Tồn của mặt hàng tại vị trí đang quản lý theo serial (có dòng chi tiết mang serial — vd đã qua Nhập hàng vào kho)? */
    @SuppressWarnings("unchecked")
    /**
     * Hàng quản lý theo serial tại vị trí: cờ mặt hàng, hoặc tồn tại vị trí đã có dòng serial (Nhập hàng vào kho). Một luật cho
     * cả ghi sổ (phiếu xuất chỉ giữ, chốt ở chứng từ serial) và đối chiếu Kết thúc xuất hàng (đếm serial Đã duyệt).
     */
    public boolean serialTracked(Long warehouseId, Long goodsId) {
        return goodsId != null && (isSerialManaged(goodsId) || (warehouseId != null && hasSerialStock(warehouseId, goodsId)));
    }

    public boolean hasSerialStock(Long warehouseId, Long goodsId) {
        List<Number> rows = query("SELECT COUNT(*) FROM STOCK_INVENTORY s JOIN STOCK_INVENTORY_DETAIL d"
                + " ON d.STOCK_INVENTORY_ID = s.STOCK_INVENTORY_ID WHERE s.WAREHOUSE_ID = :wh AND s.GOODS_ID = :goods"
                + " AND d.SERIAL_NO IS NOT NULL", Map.of("wh", warehouseId, P_GOODS, goodsId)).getResultList();
        return !rows.isEmpty() && rows.getFirst() != null && rows.getFirst().intValue() > 0;
    }

    /** Phiếu (khác {@code selfId}) có số chứng từ {@code docNo}, còn hiệu lực và chưa hủy — mới nhất trước. */
    @SuppressWarnings("unchecked")
    public Optional<Long> voucherIdByDocNo(String docNo, Long selfId) {
        List<Number> ids = query("SELECT DOC_HEADER_ID FROM DOC_HEADER WHERE DOC_NO = :no AND DOC_HEADER_ID <> :self"
                        + " AND COALESCE(STATUS, 1) = 1 AND COALESCE(APPROVAL_STATUS, 'DuThao') <> 'DaHuy'"
                        + " ORDER BY DOC_HEADER_ID DESC", Map.of("no", docNo, "self", selfId)).getResultList();
        return ids.stream().findFirst().map(Number::longValue);
    }

    /** Serial ở lưới SERIAL của chứng từ (màn Xuất hàng theo serial), bỏ dòng trống, không trùng. */
    @SuppressWarnings("unchecked")
    public List<String> serialGridValues(Long docHeaderId) {
        List<Object> rows = query("SELECT DISTINCT TRIM(VALUE) FROM DOC_GRID_ATTR WHERE DOC_HEADER_ID = :id"
                + " AND GRID_KEY = 'SERIAL' AND FIELD_KEY = 'SERIAL_NO' AND TRIM(VALUE) IS NOT NULL"
                + " ORDER BY 1", Map.of("id", docHeaderId)).getResultList();
        return rows.stream().map(String::valueOf).toList();
    }

    /** Hình thức xuất ({@code DOC_HEADER.METHOD}) của phiếu. */
    @SuppressWarnings("unchecked")
    public Optional<String> voucherMethod(Long docHeaderId) {
        List<Object> rows = query("SELECT METHOD FROM DOC_HEADER WHERE DOC_HEADER_ID = :id", Map.of("id", docHeaderId))
                .getResultList();
        return rows.stream().filter(java.util.Objects::nonNull).map(String::valueOf).findFirst();
    }

    /**
     * Xoá hẳn chi tiết biến động. KHÔNG báo feed: không chạy SELECT lấy khoá trong transaction (C2) và bảng
     * STOCK_MOVEMENT_DETAIL không nằm trong {@code feed.allowed-tables} mặc định (khoá chi tiết đã xoá không còn tra được sau commit).
     */
    public void deleteMovementDetails(Long movementId) {
        query("DELETE FROM STOCK_MOVEMENT_DETAIL WHERE MOVEMENT_ID = :id", Map.of("id", movementId)).executeUpdate();
    }

    /** APPROVED → HOLD (sửa lại bước chốt serial): rời chuỗi số dư như chưa từng trừ. */
    public void reopenMovement(Long movementId, String user) {
        update("UPDATE STOCK_MOVEMENT SET MOVEMENT_STATUS = 'HOLD', BALANCE_AFTER = NULL, APPROVED_AT = NULL,"
                + " MOVEMENT_DATE = NULL, UPDATED_BY = :user, UPDATED_AT = :now WHERE MOVEMENT_ID = :id",
                params("user", user, "now", LocalDateTime.now(ZoneId.systemDefault()), "id", movementId));
    }

    public void deleteDetail(Long detailId) {
        update("DELETE FROM STOCK_INVENTORY_DETAIL WHERE STOCK_INVENTORY_DETAIL_ID = :id", Map.of("id", detailId));
    }

    /** Dòng XUẤT đã duyệt gần nhất đưa serial này đi — để nối {@code FROM_MOVEMENT_ID} khi hàng về. */
    @SuppressWarnings("unchecked")
    public Optional<Long> lastApprovedExportOf(Long detailId) {
        List<Number> ids = query("SELECT MAX(m.MOVEMENT_ID) FROM STOCK_MOVEMENT m JOIN STOCK_MOVEMENT_DETAIL md"
                + " ON md.MOVEMENT_ID = m.MOVEMENT_ID WHERE md.STOCK_INVENTORY_DETAIL_ID = :id"
                + " AND m.MOVEMENT_TYPE = 'EXPORT' AND m.MOVEMENT_STATUS = 'APPROVED'", Map.of("id", detailId))
                .getResultList();
        return ids.stream().filter(java.util.Objects::nonNull).findFirst().map(Number::longValue);
    }

    private static final String DETAIL_SELECT = "SELECT d.STOCK_INVENTORY_DETAIL_ID, d.SERIAL_NO, COALESCE(d.QTY, 0),"
            + " d.GOODS_CONDITION, d.IMPORT_VOUCHER_NO, d.EXPORT_VOUCHER_NO FROM STOCK_INVENTORY_DETAIL d";

    private Long nextId(Sequence sequence) {
        return ((Number) entityManager.createNativeQuery(sequence.nextValSql)
                .getSingleResult()).longValue();
    }

    private void update(String sql, Map<String, Object> params) {
        query(sql, params).executeUpdate();
        feedAfterWrite(sql, params);
    }

    /**
     * Báo feed dòng STOCK_* vừa ghi. Mọi câu ghi qua {@code update()} dùng tham số {@code :id} = khoá chính của bảng đích,
     * trừ hai trường hợp xử lý riêng ({@link #deleteMovementDetails}, {@link #shiftLaterBalances}). FeedService tự hoãn
     * tới afterCommit và nuốt lỗi; bảng nào không có cấu hình TABLE thì bị bỏ qua sớm.
     */
    private void feedAfterWrite(String sql, Map<String, Object> params) {
        if (feedService == null || !(params.get("id") instanceof Number id)) {
            return;
        }
        try {
            feedAfterWriteUnsafe(sql, id);
        } catch (RuntimeException ex) {
            log.warn("Feed: bỏ qua báo STOCK_* sau ghi sổ: {}", ex.getMessage()); // lỗi feed KHÔNG làm vỡ ghi sổ kho
        }
    }

    /** Có cấu hình TABLE đang bật cho bảng này không (false khi feed.enabled=false) — chặn mọi việc phụ khi tắt. */
    private boolean feedWanted(String table) {
        return feedService != null && feedService.interested(FeedKind.TABLE, table);
    }

    private void feedAfterWriteUnsafe(String sql, Number id) {
        Matcher m = WRITE_TARGET.matcher(sql);
        if (!m.find()) {
            return;
        }
        String table = m.group(2).toUpperCase(java.util.Locale.ROOT);
        if (m.group(1).toUpperCase(java.util.Locale.ROOT).startsWith("DELETE")) {
            feedService.publishTableDeleted(table, List.of(id));
        } else {
            feedService.publishTable(table, List.of(id));
        }
    }

    /**
     * Tham số NULL thay thẳng bằng chữ {@code NULL}: bind NULL không rõ kiểu qua native query dễ vỡ trên Oracle
     * (ORA-17004 / ORA-00932) — các cột ngày, số, FK ở đây NULL là chuyện thường.
     */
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

    /** Map cho phép giá trị NULL (Map.of thì không). */
    private static Map<String, Object> params(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private static Inventory toInventory(Object[] row) {
        return new Inventory(number(row[0]), decimal(row[1]), decimal(row[2]));
    }

    private static Detail toDetail(Object[] row) {
        return new Detail(number(row[0]), row[1] == null ? null : String.valueOf(row[1]), decimal(row[2]),
                text(row[3]), text(row[4]), text(row[5]));
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Long number(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }
}
