package com.fis.report.bench;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

/** Kiểm tra nhanh kết nối JDBC Oracle: ./gradlew jdbcCheck -Pargs="<url> <user> <pass>" */
public final class JdbcCheck {
    public static void main(String[] args) throws Exception {
        String url = args.length > 0 ? args[0] : "jdbc:oracle:thin:@10.15.24.105:1521/orcl";
        String user = args.length > 1 ? args[1] : "report_owner";
        String pass = args.length > 2 ? args[2] : "report123";
        System.out.println("JDBCCHECK connecting url=" + url + " user=" + user);
        long t0 = System.currentTimeMillis();
        String query = "SELECT 1 FROM DUAL";
        if (args.length > 3) {
            query = String.join(" ", java.util.Arrays.copyOfRange(args, 3, args.length));
        }
        // Mode đặc biệt: xóa bản ghi migration THẤT BẠI trong flyway_schema_history (tên lowercase cần nháy kép).
        if ("REPAIR".equalsIgnoreCase(query.trim())) {
            query = "DELETE FROM \"flyway_schema_history\" WHERE \"success\" = 0";
        } else if (query.trim().startsWith("@")) {
            // @<path>: đọc SQL/PLSQL từ file UTF-8 (cho câu lệnh phức tạp, có tiếng Việt).
            query = new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get(query.trim().substring(1))), StandardCharsets.UTF_8).trim();
            if (query.endsWith(";") && !query.toUpperCase().contains("BEGIN")) {
                query = query.substring(0, query.length() - 1);
            }
        }
        boolean isSelect = query.trim().toUpperCase().startsWith("SELECT");
        try (Connection c = DriverManager.getConnection(url, user, pass);
             Statement st = c.createStatement()) {
            if (!isSelect) {
                int updated = st.executeUpdate(query);
                System.out.println("JDBCCHECK DML OK updated=" + updated + " ms=" + (System.currentTimeMillis() - t0));
                return;
            }
            try (ResultSet rs = st.executeQuery(query)) {
                System.out.println("JDBCCHECK OK product=" + c.getMetaData().getDatabaseProductVersion());
                int n = rs.getMetaData().getColumnCount();
                int rows = 0;
                while (rs.next() && rows < 200) {
                    StringBuilder sb = new StringBuilder("ROW ");
                    for (int i = 1; i <= n; i++) {
                        sb.append(rs.getString(i)).append(" | ");
                    }
                    System.out.println(sb);
                    rows++;
                }
                System.out.println("JDBCCHECK rows=" + rows + " ms=" + (System.currentTimeMillis() - t0));
            }
        } catch (Exception e) {
            System.out.println("JDBCCHECK FAIL (" + (System.currentTimeMillis() - t0) + "ms): "
                    + e.getClass().getSimpleName() + " -> " + e.getMessage());
        }
    }
    private JdbcCheck() {
    }
}
