package com.fis.report.jasper;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Chạy câu query của template theo 2 dạng: SELECT thường, hoặc gọi procedure Oracle trả
 * {@code SYS_REFCURSOR} — {@code {call PCK.SP_X($P{a}, $P{b}, $P{ORACLE_REF_CURSOR})}}.
 *
 * <p>Dùng chung cho Jasper fill ({@link PlSqlQueryExecuter}) và các chỗ chạy query ngoài Jasper (xuất dữ
 * liệu, chép số liệu vào {@code REPORT_INSTANCE_ATTR}) để 2 bên luôn nhận cùng một tập dòng.</p>
 *
 * <p>Jasper 7 không tự chạy được dạng {@code {call}}: lõi chỉ có {@code OracleProcedureCallHandlerFactory}
 * nạp bằng reflection class {@code com.jaspersoft.jasperreports.plsql.OracleProcedureCallHandler} — class
 * này không phát hành ở artifact công khai nào (kể cả 7.0.8).</p>
 */
public final class RefCursorCall {

    /** Tên tham số giữ chỗ cho cursor trả về (giữ tên quen thuộc của Jaspersoft Studio). */
    public static final String CURSOR_PARAM = "ORACLE_REF_CURSOR";

    /** {@code oracle.jdbc.OracleTypes.CURSOR} — khai bằng số vì ojdbc chỉ có ở runtime. */
    static final int ORACLE_CURSOR = -10;

    private RefCursorCall() {
    }

    /** Câu lệnh có phải dạng gọi procedure ({@code {call ...}} / {@code call ...}) không. */
    public static boolean isCall(String sql) {
        String s = sql == null ? "" : sql.stripLeading().toLowerCase(Locale.ROOT);
        return s.startsWith("{call") || s.startsWith("{ call") || s.startsWith("call ");
    }

    /**
     * Mở cursor dữ liệu cho câu đã dịch {@code $P{x} → ?}.
     *
     * @param names   tên tham số theo đúng thứ tự dấu {@code ?}
     * @param valueOf lấy giá trị theo tên tham số
     */
    public static QueryCursor open(Connection conn, String sql, List<String> names,
                                   Function<String, Object> valueOf, int fetchSize) throws SQLException {
        return open(conn, sql, names, valueOf, fetchSize, st -> { });
    }

    /**
     * Như {@link #open(Connection, String, List, Function, int)}, kèm {@code onPrepared} nhận statement
     * TRƯỚC khi execute — để bên gọi huỷ được câu đang chạy dở ({@code Statement.cancel()}).
     */
    public static QueryCursor open(Connection conn, String sql, List<String> names, Function<String, Object> valueOf,
                                   int fetchSize, Consumer<Statement> onPrepared) throws SQLException {
        if (!isCall(sql)) {
            PreparedStatement ps = conn.prepareStatement(sql);
            onPrepared.accept(ps);
            try {
                ps.setFetchSize(fetchSize);
                for (int i = 0; i < names.size(); i++) {
                    ps.setObject(i + 1, toJdbc(valueOf.apply(names.get(i))));
                }
                return new QueryCursor(ps, ps.executeQuery());
            } catch (SQLException | RuntimeException e) {
                ps.close();
                throw e;
            }
        }
        int cursorIndex = names.indexOf(CURSOR_PARAM) + 1;
        if (cursorIndex == 0) {
            throw new SQLException("Câu {call} phải có tham số $P{" + CURSOR_PARAM + "} nhận cursor trả về");
        }
        CallableStatement cs = conn.prepareCall(sql);
        onPrepared.accept(cs);
        try {
            for (int i = 0; i < names.size(); i++) {
                if (i + 1 == cursorIndex) {
                    cs.registerOutParameter(cursorIndex, ORACLE_CURSOR);
                } else {
                    cs.setObject(i + 1, toJdbc(valueOf.apply(names.get(i))));
                }
            }
            cs.execute();
            ResultSet rs = (ResultSet) cs.getObject(cursorIndex);
            if (rs == null) {
                throw new SQLException("Procedure không mở cursor trả về (" + CURSOR_PARAM + " = null)");
            }
            rs.setFetchSize(fetchSize);
            return new QueryCursor(cs, rs);
        } catch (SQLException | RuntimeException e) {
            cs.close();
            throw e;
        }
    }

    /** ojdbc không nhận {@code java.util.Date} trong setObject ("Invalid column type") → đổi sang Timestamp. */
    static Object toJdbc(Object value) {
        if (value instanceof java.util.Date d && !(value instanceof java.sql.Date)
                && !(value instanceof Timestamp) && !(value instanceof java.sql.Time)) {
            return new Timestamp(d.getTime());
        }
        return value;
    }

    /** Statement + ResultSet đóng cùng nhau. */
    public record QueryCursor(Statement statement, ResultSet resultSet) implements AutoCloseable {
        @Override
        public void close() throws SQLException {
            try {
                resultSet.close();
            } finally {
                statement.close();
            }
        }
    }
}
