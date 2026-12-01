package com.fis.category.repository.partner;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.fis.category.repository.partner.PartnerNativeQuery.in;
import static com.fis.category.repository.partner.PartnerNativeQuery.rows;

/**
 * Tồn kho theo LÔ tại một ngày — API 1 cung cấp cho Liên danh.
 *
 * <p><b>Lô là gì:</b> mỗi dòng {@code STOCK_INVENTORY_DETAIL} sinh ra lúc duyệt phiếu nhập; phiếu xuất trừ lô bằng dòng
 * {@code STOCK_MOVEMENT_DETAIL} trỏ cùng {@code STOCK_INVENTORY_DETAIL_ID}. Xuất hết thì dòng chi tiết bị XOÁ nhưng
 * {@code STOCK_MOVEMENT_DETAIL} còn (không FK) ⇒ tồn tại ngày T đọc trên sổ biến động, không đọc trên bảng tồn hiện thời.
 * Gộp các dòng chi tiết về biến động NHẬP đầu tiên của chúng ⇒ 1 lô = 1 lần nhập (phiếu nhập × nút kho × mặt hàng).</p>
 *
 * <p>Số dư khởi tạo ({@code OPENING_QTY}) không có biến động nhập ⇒ là lô riêng: tồn = số dư + biến động của chính nó.
 * Giới hạn đã biết: số dư khởi tạo đã xuất HẾT thì dòng chi tiết đã xoá ⇒ không dựng lại được tồn của nó ở ngày quá khứ.</p>
 *
 * <p>Ngày biến động = {@code MOVEMENT_DATE} (ngày nhập/xuất ghi trên phiếu, cho lùi ngày); dòng cũ chưa có thì ngày duyệt.
 * Chỉ tính dòng {@code MOVEMENT_STATUS = 'APPROVED'}.</p>
 *
 * @since 22/10/2026
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class PartnerStockRepository {

    private static final String MOVEMENT_DAY = "COALESCE(CAST(%1$s.MOVEMENT_DATE AS TIMESTAMP), %1$s.APPROVED_AT)";

    /**
     * Biến động NHẬP đầu tiên của từng dòng chi tiết = lô gốc của dòng đó. {@code OPENING} = tồn đầu Bộ/Ngành ghi sổ kho
     * chung (D8 23/10) — lô của nó KHÔNG điền {@code OPENING_QTY}, nên không trùng {@link #OPENING_LOTS}.
     */
    private static final String ORIGIN = """
            SELECT md0.STOCK_INVENTORY_DETAIL_ID DETAIL_ID, MIN(m0.MOVEMENT_ID) MOVEMENT_ID
            FROM STOCK_MOVEMENT_DETAIL md0
            JOIN STOCK_MOVEMENT m0 ON m0.MOVEMENT_ID = md0.MOVEMENT_ID
            WHERE m0.MOVEMENT_TYPE IN ('IMPORT','OPENING') AND m0.MOVEMENT_STATUS = 'APPROVED' AND md0.QTY > 0
            GROUP BY md0.STOCK_INVENTORY_DETAIL_ID
            """;

    /** Lô sinh từ phiếu nhập: [LOT_KIND, WAREHOUSE_ID, GOODS_ID, VOUCHER_ID, QTY, LOT_PRICE, DEADLINE, LOT_DATE]. */
    private static final String IMPORT_LOTS = """
            SELECT 'IMPORT' LOT_KIND, mi.WAREHOUSE_ID, mi.GOODS_ID, mi.VOUCHER_ID, lot.QTY,
                   COALESCE((SELECT MAX(x.UNIT_PRICE) FROM STOCK_MOVEMENT_DETAIL x
                              WHERE x.MOVEMENT_ID = mi.MOVEMENT_ID AND x.QTY > 0),
                            (SELECT MAX(d.UNIT_PRICE) FROM STOCK_INVENTORY_DETAIL d JOIN STOCK_MOVEMENT_DETAIL x
                              ON x.STOCK_INVENTORY_DETAIL_ID = d.STOCK_INVENTORY_DETAIL_ID WHERE x.MOVEMENT_ID = mi.MOVEMENT_ID)) LOT_PRICE,
                   (SELECT MIN(d.STORAGE_DEADLINE) FROM STOCK_INVENTORY_DETAIL d JOIN STOCK_MOVEMENT_DETAIL x
                      ON x.STOCK_INVENTORY_DETAIL_ID = d.STOCK_INVENTORY_DETAIL_ID WHERE x.MOVEMENT_ID = mi.MOVEMENT_ID) DEADLINE,
                   %s LOT_DATE
            FROM (SELECT src.MOVEMENT_ID, SUM(md.QTY) QTY
                  FROM STOCK_MOVEMENT_DETAIL md
                  JOIN STOCK_MOVEMENT m ON m.MOVEMENT_ID = md.MOVEMENT_ID
                  JOIN (%s) src ON src.DETAIL_ID = md.STOCK_INVENTORY_DETAIL_ID
                  WHERE m.MOVEMENT_STATUS = 'APPROVED' AND %s < :nextDay
                  GROUP BY src.MOVEMENT_ID) lot
            JOIN STOCK_MOVEMENT mi ON mi.MOVEMENT_ID = lot.MOVEMENT_ID
            """.formatted(MOVEMENT_DAY.formatted("mi"), ORIGIN, MOVEMENT_DAY.formatted("m"));

    /** Lô số dư khởi tạo — cùng thứ tự cột với {@link #IMPORT_LOTS}. */
    private static final String OPENING_LOTS = """
            SELECT 'OPENING' LOT_KIND, si.WAREHOUSE_ID, si.GOODS_ID, NULL VOUCHER_ID,
                   d.OPENING_QTY + COALESCE((SELECT SUM(x.QTY) FROM STOCK_MOVEMENT_DETAIL x
                      JOIN STOCK_MOVEMENT m ON m.MOVEMENT_ID = x.MOVEMENT_ID
                      WHERE x.STOCK_INVENTORY_DETAIL_ID = d.STOCK_INVENTORY_DETAIL_ID
                        AND m.MOVEMENT_STATUS = 'APPROVED' AND %s < :nextDay), 0) QTY,
                   d.UNIT_PRICE LOT_PRICE, d.STORAGE_DEADLINE DEADLINE, CAST(d.OPENING_DATE AS TIMESTAMP) LOT_DATE
            FROM STOCK_INVENTORY_DETAIL d
            JOIN STOCK_INVENTORY si ON si.STOCK_INVENTORY_ID = d.STOCK_INVENTORY_ID
            WHERE d.OPENING_QTY IS NOT NULL AND (d.OPENING_DATE IS NULL OR d.OPENING_DATE < :nextDay)
            """.formatted(MOVEMENT_DAY.formatted("m"));

    /**
     * Đơn giá ghi trên dòng hàng của phiếu nhập (lưới GOODS) — dùng khi lô không còn dòng chi tiết mang giá. Mặt hàng
     * lặp nhiều dòng thì lấy dòng ĐẦU (ROW_NO nhỏ nhất): {@code VALUE} là chuỗi, MAX theo chữ cho '95000' > '100000'.
     */
    private static final String GRID_PRICE = """
            (SELECT MAX(p.VALUE) FROM DOC_GRID_ATTR p
             WHERE p.DOC_HEADER_ID = l.VOUCHER_ID AND p.GRID_KEY = 'GOODS' AND p.FIELD_KEY = 'UNIT_PRICE'
               AND p.ROW_NO = (SELECT MIN(k.ROW_NO) FROM DOC_GRID_ATTR k WHERE k.DOC_HEADER_ID = l.VOUCHER_ID
                                 AND k.GRID_KEY = 'GOODS' AND k.FIELD_KEY = 'GOODS_ID' AND k.VALUE = TO_CHAR(l.GOODS_ID)))
            """;

    private static final String ATTR = "(SELECT MAX(a.VALUE) FROM DOC_ATTR a WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID"
            + " AND a.FIELD_KEY = '%s')";
    private static final String FROM_DOC_HEADER_WHERE = " FROM DOC_HEADER h WHERE ";

    private final EntityManager entityManager;

    /**
     * Lô còn hàng tại ngày {@code asOf}. Cột: [0 LOT_KIND, 1 WAREHOUSE_ID, 2 CODE kho, 3 NAME kho, 4 GOODS_ID, 5 GOODS_CODE,
     * 6 GOODS_NAME, 7 tên ĐVT, 8 QTY, 9 giá lô, 10 giá trên phiếu (chuỗi), 11 hạn lô, 12 ngày lô, 13 thời gian lưu kho (tháng),
     * 14 số phiếu nhập, 15 PLAN_YEAR cột, 16 PLAN_YEAR trường động, 17 CONTRACT_NO cột, 18 CONTRACT_NO trường động,
     * 19 VOUCHER_ID].
     *
     * @param warehouseIds nhánh kho đã chọn (gồm nút con); {@code null} = mọi kho
     * @param goodsCode    mã hàng; {@code null} = mọi hàng
     */
    public List<Object[]> lots(Collection<Long> warehouseIds, String goodsCode, LocalDate asOf) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("nextDay", asOf.plusDays(1).atStartOfDay());
        // DOC_HEADER KHÔNG join ở đây: luật phân quyền DOC_HEADER (IN view V_NH_DOCUMENT_SCOPE) chèn vào ON của LEFT JOIN
        // làm Oracle tính lại view theo từng dòng lô (~94 s với 190 lô). Thông tin phiếu lấy 1 lần ở voucherInfo().
        StringBuilder sql = new StringBuilder("SELECT l.LOT_KIND, l.WAREHOUSE_ID, w.CODE, w.NAME, l.GOODS_ID, g.GOODS_CODE,"
                + " g.GOODS_NAME, COALESCE(u.NAME, g.UOM), l.QTY, l.LOT_PRICE, " + GRID_PRICE + ", l.DEADLINE, l.LOT_DATE,"
                + " g.STORAGE_DURATION, l.VOUCHER_ID"
                + " FROM (" + IMPORT_LOTS + " UNION ALL " + OPENING_LOTS + ") l"
                + " JOIN GOODS g ON g.GOODS_ID = l.GOODS_ID"
                // JOIN (không LEFT): phân quyền dữ liệu chèn điều kiện kho vào ON — LEFT JOIN thì lô ngoài quyền vẫn ra.
                + " JOIN WAREHOUSE w ON w.WAREHOUSE_ID = l.WAREHOUSE_ID"
                + " LEFT JOIN AP_DOMAIN u ON u.TYPE = 'UNIT' AND u.CODE = g.UOM"
                + " WHERE l.QTY > 0");
        if (warehouseIds != null) {
            sql.append(" AND ").append(in("l.WAREHOUSE_ID", warehouseIds, "warehouses", params));
        }
        if (goodsCode != null) {
            sql.append(" AND g.GOODS_CODE = :goodsCode");
            params.put("goodsCode", goodsCode);
        }
        sql.append(" ORDER BY w.CODE, g.GOODS_CODE, l.LOT_DATE");
        List<Object[]> lots = rows(entityManager, sql.toString(), params);
        Set<Long> vouchers = new LinkedHashSet<>();
        lots.forEach(r -> {
            if (r[14] != null) {
                vouchers.add(((Number) r[14]).longValue());
            }
        });
        Map<Long, Object[]> info = voucherInfo(vouchers);
        List<Object[]> result = new ArrayList<>(lots.size());
        for (Object[] r : lots) {
            Object[] head = r[14] == null ? null : info.get(((Number) r[14]).longValue());
            Object[] row = new Object[20];
            System.arraycopy(r, 0, row, 0, 14);
            if (head != null) {
                System.arraycopy(head, 1, row, 14, 5);
            }
            row[19] = r[14];
            result.add(row);
        }
        // Thứ tự cũ: ORDER BY kho, hàng, ngày lô, số phiếu (NULL cuối). Sort ổn định ⇒ hoà khoá giữ thứ tự SQL.
        result.sort(Comparator.comparing((Object[] r) -> (String) r[2], Comparator.nullsLast(Comparator.<String>naturalOrder()))
                .thenComparing(r -> (String) r[5], Comparator.nullsLast(Comparator.<String>naturalOrder()))
                .thenComparing(r -> instantOf(r[12]), Comparator.nullsLast(Comparator.<Instant>naturalOrder()))
                .thenComparing(r -> (String) r[14], Comparator.nullsLast(Comparator.<String>naturalOrder())));
        return result;
    }

    /** Khoá sắp theo ngày lô; kiểu lạ ⇒ WARN và null (xếp cuối) — không im lặng coi như bằng nhau. */
    static Instant instantOf(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof java.sql.Date d) {
            return d.toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC);
        }
        if (value instanceof java.util.Date d) {
            return d.toInstant();
        }
        if (value instanceof LocalDateTime t) {
            return t.toInstant(ZoneOffset.UTC);
        }
        if (value instanceof LocalDate d) {
            return d.atStartOfDay().toInstant(ZoneOffset.UTC);
        }
        if (value instanceof OffsetDateTime o) {
            return o.toInstant();
        }
        if (value instanceof String s) {
            Instant parsed = parseIso(s.trim());
            if (parsed != null) {
                return parsed;
            }
        }
        log.warn("Ngày lô kiểu không nhận ra khi sắp xếp stock-lots: {} ({})", value, value.getClass().getName());
        return null;
    }

    private static Instant parseIso(String s) {
        try {
            return OffsetDateTime.parse(s).toInstant();
        } catch (java.time.format.DateTimeParseException ignored) {
            // thử dạng không múi giờ
        }
        try {
            return LocalDateTime.parse(s.replace(' ', 'T')).toInstant(ZoneOffset.UTC);
        } catch (java.time.format.DateTimeParseException ignored) {
            // thử dạng chỉ ngày
        }
        try {
            return LocalDate.parse(s).atStartOfDay().toInstant(ZoneOffset.UTC);
        } catch (java.time.format.DateTimeParseException ignored) {
            return null;
        }
    }

    /**
     * Thông tin phiếu nhập của các lô, 1 truy vấn cho cả trang (vẫn qua phân quyền DOC_HEADER — phiếu ngoài quyền không có
     * dòng ⇒ lô ra không số phiếu/hợp đồng, như LEFT JOIN trước đây): [DOC_HEADER_ID, DOC_NO, PLAN_YEAR cột, PLAN_YEAR trường
     * động, CONTRACT_NO cột, CONTRACT_NO trường động].
     */
    private Map<Long, Object[]> voucherInfo(Collection<Long> voucherIds) {
        Map<Long, Object[]> info = new HashMap<>();
        if (voucherIds.isEmpty()) {
            return info;
        }
        Map<String, Object> params = new LinkedHashMap<>();
        rows(entityManager, "SELECT h.DOC_HEADER_ID, h.DOC_NO, h.PLAN_YEAR, " + ATTR.formatted("PLAN_YEAR")
                + ", h.CONTRACT_NO, " + ATTR.formatted("CONTRACT_NO") + FROM_DOC_HEADER_WHERE
                + in("h.DOC_HEADER_ID", voucherIds, "vouchers", params), params)
                .forEach(r -> info.put(((Number) r[0]).longValue(), r));
        return info;
    }

    /** Số QĐ ghi trên phiếu nhập kho (cột hoặc trường động): [DOC_HEADER_ID, DECISION_NO cột, DECISION_NO trường động]. */
    public List<Object[]> voucherDecisions(Collection<Long> voucherIds) {
        Map<String, Object> params = new LinkedHashMap<>();
        return rows(entityManager, "SELECT h.DOC_HEADER_ID, h.DECISION_NO, " + ATTR.formatted("DECISION_NO")
                + FROM_DOC_HEADER_WHERE + in("h.DOC_HEADER_ID", voucherIds, "ids", params), params);
    }

    /**
     * Quyết định nhập hàng (loại = {@code decisionTypes}, DOC_EXECUTION_CONFIG {@code partner-import-decision-doc-types}; còn hiệu lực, chưa hủy — QĐ nhập hàng không qua ký nên không đòi Đã duyệt) theo
     * Số văn bản: [DOC_NO, Đợt nhập (IMPORT_ROUND), Số văn bản căn cứ (DECISION_NO trường động)].
     */
    public List<Object[]> importDecisions(Collection<String> decisionTypes, Collection<String> docNos) {
        Map<String, Object> params = new LinkedHashMap<>();
        return rows(entityManager, "SELECT h.DOC_NO, " + ATTR.formatted("IMPORT_ROUND") + ", " + ATTR.formatted("DECISION_NO")
                + FROM_DOC_HEADER_WHERE + in("h.DOC_TYPE_CODE", decisionTypes, "decisionTypes", params)
                + " AND COALESCE(h.STATUS, 1) = 1"
                + " AND COALESCE(h.APPROVAL_STATUS, 'DuThao') <> 'DaHuy' AND " + in("h.DOC_NO", docNos, "nos", params), params);
    }

    /** Năm sản xuất theo dòng hàng hợp đồng: [CONTRACT_NO, GOODS_ID, MANUFACTURE_YEAR]. */
    public List<Object[]> manufactureYears(Collection<String> contractNos) {
        Map<String, Object> params = new LinkedHashMap<>();
        return rows(entityManager, "SELECT c.CONTRACT_NO, cg.GOODS_ID, MAX(cg.MANUFACTURE_YEAR) FROM SYNC_CONTRACT_GOODS cg"
                + " JOIN SYNC_CONTRACT c ON c.CONTRACT_ID = cg.CONTRACT_ID WHERE "
                + in("c.CONTRACT_NO", contractNos, "contracts", params)
                + " GROUP BY c.CONTRACT_NO, cg.GOODS_ID", params);
    }
}
