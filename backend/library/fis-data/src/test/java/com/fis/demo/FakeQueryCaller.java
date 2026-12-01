package com.fis.demo;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

/** Giả lập code nghiệp vụ (ngoài gói hạ tầng com.fis.data.jdbc) chạy SQL — để kiểm "dòng chết". */
public final class FakeQueryCaller {

    private FakeQueryCaller() {
    }

    public static void runPrepared(DataSource ds, String sql, Object... binds) throws SQLException {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < binds.length; i++) {
                if (binds[i] == null) {
                    ps.setNull(i + 1, java.sql.Types.VARCHAR);
                } else {
                    ps.setObject(i + 1, binds[i]);
                }
            }
            ps.executeQuery().close();
        }
    }

    public static void runBatch(DataSource ds, String sql, int... ids) throws SQLException {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int id : ids) {
                ps.setInt(1, id);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    public static void runPlain(DataSource ds, String sql) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }
}
