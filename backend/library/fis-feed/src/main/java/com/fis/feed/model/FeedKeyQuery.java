package com.fis.feed.model;

import java.util.Map;
import java.util.Set;

/**
 * Tập câu truy vấn khoá ĐĂNG KÝ SẴN cho điểm đẩy "theo truy vấn" (thao tác ghi hàng loạt không biết trước khoá).
 * SQL là hằng của enum — nơi gọi chỉ truyền MÃ câu + tham số bind, không bao giờ truyền chuỗi SQL (R1: không có đường nào
 * để đầu vào ngoài chạy SQL tuỳ ý). Mỗi câu trả về MỘT cột khoá chính số, chạy SAU commit trên executor feed.
 */
public enum FeedKeyQuery {

    /** Các dòng STOCK_MOVEMENT APPROVED ghi sổ SAU dòng bị huỷ (số dư bị dời). Tham số: {@code inv}, {@code cancelled}. */
    LATER_APPROVED_MOVEMENTS("STOCK_MOVEMENT", Set.of("inv", "cancelled"), """
            SELECT m.MOVEMENT_ID FROM STOCK_MOVEMENT m
            WHERE m.STOCK_INVENTORY_ID = :inv AND m.MOVEMENT_STATUS = 'APPROVED' AND m.BALANCE_AFTER IS NOT NULL
              AND m.MOVEMENT_ID <> :cancelled
              AND (m.APPROVED_AT > (SELECT c.APPROVED_AT FROM STOCK_MOVEMENT c WHERE c.MOVEMENT_ID = :cancelled)
                   OR (m.APPROVED_AT = (SELECT c.APPROVED_AT FROM STOCK_MOVEMENT c WHERE c.MOVEMENT_ID = :cancelled)
                       AND m.MOVEMENT_ID > :cancelled))
            ORDER BY m.MOVEMENT_ID"""),

    /** Mọi dòng số dư khởi tạo (STOCK_INVENTORY_DETAIL có OPENING_QTY). Không tham số. */
    OPENING_BALANCE_DETAILS("STOCK_INVENTORY_DETAIL", Set.of(), """
            SELECT STOCK_INVENTORY_DETAIL_ID FROM STOCK_INVENTORY_DETAIL WHERE OPENING_QTY IS NOT NULL
            ORDER BY STOCK_INVENTORY_DETAIL_ID""");

    /** Tên tham số bind của số dòng tối đa trong {@link #limitedSql()}. */
    public static final String LIMIT_PARAM = "feedKeyLimit";

    private final String table;
    private final Set<String> paramNames;
    private final String sql;
    private final String limitedSql;

    FeedKeyQuery(String table, Set<String> paramNames, String sql) {
        this.table = table;
        this.paramNames = paramNames;
        this.sql = sql;
        this.limitedSql = sql + " FETCH FIRST :" + LIMIT_PARAM + " ROWS ONLY";
    }

    /** Bảng nguồn (khoá trả về là khoá chính của bảng này). */
    public String table() {
        return table;
    }

    public String sql() {
        return sql;
    }

    /** {@link #sql()} giới hạn số dòng; số dòng tối đa là tham số bind {@link #LIMIT_PARAM} (dựng sẵn, không ghép lúc chạy). */
    public String limitedSql() {
        return limitedSql;
    }

    /** Tham số phải khớp ĐÚNG tập tên đã đăng ký (thiếu/thừa ⇒ {@link IllegalArgumentException}). */
    public void requireParams(Map<String, Object> params) {
        if (!paramNames.equals(params.keySet()) || params.values().stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("Tham số của " + name() + " phải đúng " + paramNames + " và khác null");
        }
    }
}
