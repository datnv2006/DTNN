package com.fis.demo;

import java.sql.SQLException;
import java.sql.SQLRecoverableException;

/** Giả lập code nghiệp vụ (gói ngoài tầng hạ tầng) gọi Oracle rồi bị lỗi — để kiểm "dòng chết". */
public final class FakeOracleRepository {

    public static final String SQL = "SELECT 1 FROM (SELECT DISTINCT s.GOODS_ID VALUE FROM V_NH_GOODS_SOURCE s) o WHERE o.VALUE = ?";

    /** Giống {@code org.hibernate.JDBCException}: có {@code getSQL()}. */
    public static class FakeJdbcException extends RuntimeException {
        private final String sql;

        public FakeJdbcException(String message, SQLException cause, String sql) {
            super(message, cause);
            this.sql = sql;
        }

        public String getSQL() {
            return sql;
        }
    }

    private FakeOracleRepository() {
    }

    public static void containsSqlOption() {
        SQLException cause = new SQLRecoverableException(
                "ORA-03113: database connection closed by peer (connection_type=client)\nhttps://docs.oracle.com", "08006", 3113);
        throw new FakeJdbcException("JDBC exception executing SQL [" + SQL + "]", cause, SQL);
    }
}
