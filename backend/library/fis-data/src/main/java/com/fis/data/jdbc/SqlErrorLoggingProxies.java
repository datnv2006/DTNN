package com.fis.data.jdbc;

import com.fis.common.util.AppStackFrames;
import com.fis.common.util.SqlErrorTexts;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.BatchUpdateException;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * Bọc {@link Connection}/{@link Statement} bằng JDK proxy để khi Oracle ném {@link SQLException} ở {@code prepare*}
 * hoặc {@code execute*} thì biết ĐÚNG câu SQL, tham số và dòng code gọi — kể cả khi tầng trên nuốt mất cause.
 * Câu chạy thành công không ghi gì; chi phí là ghi lại tham số {@code setXxx} vào map của statement.
 * Chưa phủ lỗi phát sinh khi đọc {@code ResultSet} (lỗi đó vẫn đi tới {@code GlobalExceptionHandler}).
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SqlErrorLoggingProxies {

    static final int MAX_SQL_LENGTH = 4000;
    static final int MAX_BIND_LENGTH = 200;
    static final int MAX_BINDS_LENGTH = 2000;

    /**
     * Một câu SQL chết. {@code binds} đã định dạng (giá trị thật hoặc chỉ kiểu:độ dài, tuỳ cấu hình);
     * {@code location} = khung {@code com.fis.*} đầu tiên của luồng đang chạy.
     */
    public record SqlFailure(String code, String sql, String binds, String location, SQLException error) {
    }

    /** Cách ghi tham số: {@code showValues=false} ⇒ chỉ {@code <String:12>} — không lộ dữ liệu cá nhân ra log. */
    public record Options(boolean showValues) {
        public static final Options MASKED = new Options(false);
    }

    public static Connection wrap(Connection target, Consumer<SqlFailure> sink, Options options) {
        if (target == null || Proxy.isProxyClass(target.getClass())
                && Proxy.getInvocationHandler(target) instanceof ConnectionHandler) {
            return target;
        }
        return (Connection) Proxy.newProxyInstance(SqlErrorLoggingProxies.class.getClassLoader(),
                new Class<?>[]{Connection.class}, new ConnectionHandler(target, sink, options));
    }

    private record ConnectionHandler(Connection target, Consumer<SqlFailure> sink, Options options)
            implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            Object own = identity(proxy, name, args);
            if (own != null) {
                return own;
            }
            String sql = args != null && args.length > 0 && args[0] instanceof String s ? s : null;
            Object result;
            try {
                result = method.invoke(target, args);
            } catch (InvocationTargetException e) {
                // Driver kiểm câu ngay lúc prepare (H2; Oracle khi sai cú pháp) ⇒ lỗi ra từ đây, chưa có statement
                if (e.getCause() instanceof SQLException sqlEx && name.startsWith("prepare")) {
                    report(sink, sqlEx, sql, "");
                }
                throw e.getCause();
            }
            if (result instanceof Statement st && !Proxy.isProxyClass(st.getClass())) {
                return Proxy.newProxyInstance(SqlErrorLoggingProxies.class.getClassLoader(),
                        new Class<?>[]{statementType(st)},
                        new StatementHandler(st, sql, sink, options));
            }
            return result;
        }

        /** Giao diện JDBC hẹp nhất của statement, để proxy giữ nguyên các phương thức {@code setXxx}/{@code call}. */
        private static Class<? extends Statement> statementType(Statement st) {
            if (st instanceof CallableStatement) {
                return CallableStatement.class;
            }
            if (st instanceof PreparedStatement) {
                return PreparedStatement.class;
            }
            return Statement.class;
        }
    }

    private static final class StatementHandler implements InvocationHandler {
        private final Statement target;
        private final Consumer<SqlFailure> sink;
        private final Options options;
        private final Map<Integer, Object> binds = new TreeMap<>();
        /** Tham số từng dòng {@code addBatch()} — để báo đúng dòng hỏng của {@code BatchUpdateException}. */
        private final List<Map<Integer, Object>> batchRows = new ArrayList<>();
        private String sql;

        StatementHandler(Statement target, String preparedSql, Consumer<SqlFailure> sink, Options options) {
            this.target = target;
            this.sql = preparedSql;
            this.sink = sink;
            this.options = options;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            Object own = identity(proxy, name, args);
            if (own != null) {
                return own;
            }
            trackBinds(name, args);
            boolean execute = name.startsWith("execute");
            try {
                return method.invoke(target, args);
            } catch (InvocationTargetException e) {
                if (execute && e.getCause() instanceof SQLException sqlEx) {
                    String executed = args != null && args.length > 0 && args[0] instanceof String s ? s : sql;
                    report(sink, sqlEx, executed, failedBinds(sqlEx));
                }
                throw e.getCause();
            } finally {
                if (name.startsWith("executeBatch") || name.startsWith("executeLargeBatch")) {
                    batchRows.clear();
                }
            }
        }

        /** Ghi nhớ tham số {@code setXxx} và các dòng {@code addBatch()} trước khi chuyển lời gọi xuống driver. */
        private void trackBinds(String name, Object[] args) {
            if (name.startsWith("set") && args != null && args.length >= 2 && args[0] instanceof Integer idx) {
                binds.put(idx, name.equals("setNull") ? null : args[1]);
            } else if ("clearParameters".equals(name)) {
                binds.clear();
            } else if ("addBatch".equals(name)) {
                if (args != null && args.length == 1 && args[0] instanceof String s) {
                    sql = s;
                }
                batchRows.add(new TreeMap<>(binds));
            } else if ("clearBatch".equals(name)) {
                batchRows.clear();
            }
        }

        private String failedBinds(SQLException sqlEx) {
            if (sqlEx instanceof BatchUpdateException b && !batchRows.isEmpty()) {
                int failed = b.getUpdateCounts() == null ? -1 : b.getUpdateCounts().length;
                if (failed >= 0 && failed < batchRows.size()) {
                    return "batch dòng " + (failed + 1) + "/" + batchRows.size() + ": "
                            + formatBinds(batchRows.get(failed), options);
                }
                return "batch " + batchRows.size() + " dòng, không xác định dòng hỏng";
            }
            return formatBinds(binds, options);
        }
    }

    /** {@code equals}/{@code hashCode}/{@code unwrap} của chính proxy — không chuyển xuống đối tượng gốc. */
    private static Object identity(Object proxy, String name, Object[] args) {
        return switch (name) {
            case "equals" -> args != null && args.length == 1 && proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "unwrap" -> args != null && args.length == 1 && args[0] instanceof Class<?> iface
                    && iface.isInstance(proxy) ? proxy : null;
            default -> null;
        };
    }

    private static void report(Consumer<SqlFailure> sink, SQLException sqlEx, String sql, String binds) {
        try {
            sink.accept(new SqlFailure(SqlErrorTexts.codeOf(sqlEx), SqlErrorTexts.abbreviate(sql, MAX_SQL_LENGTH),
                    binds, AppStackFrames.firstAppFrame(new Throwable().getStackTrace()), sqlEx));
        } catch (RuntimeException ignore) {
            // ghi log hỏng không được che lỗi SQL thật
        }
    }

    static String formatBinds(Map<Integer, Object> binds, Options options) {
        if (binds.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, Object> e : binds.entrySet()) {
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            sb.append(e.getKey()).append('=').append(formatValue(e.getValue(), options));
            if (sb.length() > MAX_BINDS_LENGTH) {
                return sb.substring(0, MAX_BINDS_LENGTH) + "…";
            }
        }
        return sb.toString();
    }

    private static String formatValue(Object v, Options options) {
        if (v == null) {
            return "NULL";
        }
        if (!options.showValues()) {
            return v instanceof CharSequence cs ? "<" + v.getClass().getSimpleName() + ":" + cs.length() + ">"
                    : "<" + v.getClass().getSimpleName() + ">";
        }
        return "'" + SqlErrorTexts.abbreviate(String.valueOf(v), MAX_BIND_LENGTH) + "'";
    }
}
