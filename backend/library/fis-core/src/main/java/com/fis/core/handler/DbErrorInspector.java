package com.fis.core.handler;

import com.fis.common.util.AppStackFrames;
import com.fis.common.util.SqlErrorTexts;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.lang.reflect.Method;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Bóc thông tin lỗi CSDL khỏi chuỗi {@code cause} để log ra được: mã ORA, câu SQL chết và dòng code ứng dụng gọi nó.
 *
 * <p>fis-core KHÔNG phụ thuộc spring-tx / spring-jdbc / Hibernate (service nào cũng dùng, kể cả service không có
 * JPA) nên mọi thứ dò theo {@code java.sql.SQLException} của JDK và gọi phương thức theo TÊN:
 * <ul>
 *   <li>{@code getSQL()} — {@code org.hibernate.JDBCException} (native query, JPA)</li>
 *   <li>{@code getSql()} — {@code org.springframework.jdbc.UncategorizedSQLException}, {@code BadSqlGrammarException}</li>
 *   <li>{@code getApplicationException()} — {@code org.springframework.transaction.TransactionSystemException}:
 *       lỗi gốc bị lỗi rollback đè (vd ORA-03113 giữa transaction ⇒ "Unable to rollback against JDBC Connection")</li>
 * </ul>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DbErrorInspector {

    /** Câu SQL ghi log tối đa ngần này ký tự — đủ thấy bảng/view, không làm phình log. */
    static final int MAX_SQL_LENGTH = 4000;

    /** Thông tin lỗi CSDL; {@code sql}/{@code location} có thể null khi không dò được. */
    public record DbError(String code, String sqlState, String dbMessage, String sql, String location) {
    }

    /**
     * Lỗi gốc của {@code TransactionSystemException} (rollback thất bại đè lên lỗi nghiệp vụ); không phải loại đó
     * hoặc không giữ lỗi gốc thì trả chính {@code ex}.
     */
    public static Throwable applicationException(Throwable ex) {
        // S1872: fis-core không có spring-tx trên classpath nên không dùng được instanceof (xem javadoc lớp)
        if (ex == null || !"org.springframework.transaction.TransactionSystemException".equals(ex.getClass().getName())) { // NOSONAR
            return ex;
        }
        Object app = invoke(ex, "getApplicationException");
        return app instanceof Throwable t ? t : ex;
    }

    /** Có {@link SQLException} trong chuỗi cause ⇒ thông tin lỗi CSDL; không có ⇒ rỗng. */
    public static Optional<DbError> inspect(Throwable ex) {
        SQLException sqlEx = null;
        String sql = null;
        Map<Throwable, Boolean> seen = new IdentityHashMap<>();
        for (Throwable t = ex; t != null && seen.put(t, Boolean.TRUE) == null; t = t.getCause()) {
            if (sql == null) {
                sql = sqlOf(t);
            }
            if (t instanceof SQLException s) {
                sqlEx = s;
                break;
            }
        }
        if (sqlEx == null) {
            return Optional.empty();
        }
        return Optional.of(new DbError(SqlErrorTexts.codeOf(sqlEx), sqlEx.getSQLState(),
                SqlErrorTexts.firstLine(sqlEx.getMessage()), SqlErrorTexts.abbreviate(sql, MAX_SQL_LENGTH), firstAppFrame(ex)));
    }

    /**
     * Khung {@code com.fis.*} sâu nhất về phía nguyên nhân: duyệt từ cause gốc ra ngoài, lấy khung ứng dụng đầu tiên
     * ({@link AppStackFrames}) ⇒ vd {@code DocFieldOptionService.containsSqlOption:169}.
     */
    static String firstAppFrame(Throwable ex) {
        List<Throwable> chain = new ArrayList<>();
        Map<Throwable, Boolean> seen = new IdentityHashMap<>();
        for (Throwable t = ex; t != null && seen.put(t, Boolean.TRUE) == null; t = t.getCause()) {
            chain.add(t);
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            String frame = AppStackFrames.firstAppFrame(chain.get(i).getStackTrace());
            if (frame != null) {
                return frame;
            }
        }
        return null;
    }

    private static String sqlOf(Throwable t) {
        for (String name : new String[]{"getSQL", "getSql"}) {
            Object v = invoke(t, name);
            if (v instanceof String s && !s.isBlank()) {
                return s;
            }
        }
        return null;
    }

    private static Object invoke(Object target, String method) {
        try {
            Method m = target.getClass().getMethod(method);
            return m.getParameterCount() == 0 ? m.invoke(target) : null;
        } catch (ReflectiveOperationException | RuntimeException ignore) {
            return null; // không có phương thức này ⇒ không phải loại exception đó
        }
    }
}
