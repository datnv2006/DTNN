package com.fis.data.jdbc;

import com.fis.demo.FakeQueryCaller;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SqlErrorLoggingDataSourceTest {

    private final List<SqlErrorLoggingProxies.SqlFailure> failures = new ArrayList<>();
    private DriverManagerDataSource raw;
    private DataSource ds;

    @BeforeEach
    void setUp() throws SQLException {
        raw = new DriverManagerDataSource("jdbc:h2:mem:sqlerr;DB_CLOSE_DELAY=-1", "sa", "");
        ds = new SqlErrorLoggingDataSource(raw, failures::add, new SqlErrorLoggingProxies.Options(true));
        FakeQueryCaller.runPlain(ds, "CREATE TABLE IF NOT EXISTS T_OK (ID INT, NAME VARCHAR(50))");
        failures.clear();
    }

    @Test
    void failedPreparedStatementReportsSqlBindsCodeAndCaller() {
        String sql = "SELECT CAST(? AS INT) AS N, CAST(? AS VARCHAR(10)) AS S";

        // lỗi lúc chạy (đổi kiểu 'abc' sang INT), không phải lúc prepare ⇒ có đủ tham số
        assertThatThrownBy(() -> FakeQueryCaller.runPrepared(ds, sql, "abc", null)).isInstanceOf(SQLException.class);

        assertThat(failures).hasSize(1);
        SqlErrorLoggingProxies.SqlFailure f = failures.get(0);
        assertThat(f.sql()).isEqualTo(sql);
        assertThat(f.binds()).isEqualTo("1='abc', 2=NULL");
        assertThat(f.code()).startsWith("ERR-");
        assertThat(f.location()).startsWith("FakeQueryCaller.runPrepared:");
    }

    @Test
    void failureAtPrepareTimeStillReportsSql() {
        String sql = "SELECT * FROM T_KHONG_CO WHERE ID = ?";

        assertThatThrownBy(() -> FakeQueryCaller.runPrepared(ds, sql, 52)).isInstanceOf(SQLException.class);

        assertThat(failures).singleElement().satisfies(f -> {
            assertThat(f.sql()).isEqualTo(sql);
            assertThat(f.binds()).isEmpty();
            assertThat(f.location()).startsWith("FakeQueryCaller.runPrepared:");
        });
    }

    @Test
    void failedPlainStatementReportsSqlArgument() {
        assertThatThrownBy(() -> FakeQueryCaller.runPlain(ds, "SELEC 1")).isInstanceOf(SQLException.class);

        assertThat(failures).singleElement().satisfies(f -> {
            assertThat(f.sql()).isEqualTo("SELEC 1");
            assertThat(f.location()).startsWith("FakeQueryCaller.runPlain:");
        });
    }

    @Test
    void successfulQueriesReportNothing() throws SQLException {
        FakeQueryCaller.runPrepared(ds, "SELECT * FROM T_OK WHERE ID = ?", 1);
        FakeQueryCaller.runPlain(ds, "SELECT COUNT(*) FROM T_OK");

        assertThat(failures).isEmpty();
    }

    @Test
    void unwrapStillReachesTargetAndPostProcessorWrapsOnce() throws SQLException {
        assertThat(ds.unwrap(DriverManagerDataSource.class)).isSameAs(raw);
        try (Connection c = ds.getConnection()) {
            assertThat(c.unwrap(Connection.class)).isSameAs(c);
        }
        SqlErrorLoggingDataSourcePostProcessor pp = new SqlErrorLoggingDataSourcePostProcessor();
        Object wrapped = pp.postProcessAfterInitialization(raw, "dataSource");
        assertThat(wrapped).isInstanceOf(SqlErrorLoggingDataSource.class);
        assertThat(pp.postProcessAfterInitialization(wrapped, "dataSource")).isSameAs(wrapped);
        assertThat(pp.postProcessAfterInitialization("khác", "x")).isEqualTo("khác");
    }

    @Test
    void bindValuesMaskedByDefault() {
        DataSource masked = new SqlErrorLoggingDataSource(raw, failures::add, SqlErrorLoggingProxies.Options.MASKED);

        assertThatThrownBy(() -> FakeQueryCaller.runPrepared(masked, "SELECT CAST(? AS INT) AS N, CAST(? AS VARCHAR(10)) AS S",
                "0912345678x", null)).isInstanceOf(SQLException.class);

        assertThat(failures).singleElement().satisfies(f -> assertThat(f.binds()).isEqualTo("1=<String:11>, 2=NULL"));
    }

    @Test
    void batchFailureReportsFailingRowBinds() throws SQLException {
        FakeQueryCaller.runPlain(ds, "CREATE TABLE IF NOT EXISTS T_UQ (ID INT PRIMARY KEY)");
        FakeQueryCaller.runPlain(ds, "DELETE FROM T_UQ");
        failures.clear();

        assertThatThrownBy(() -> FakeQueryCaller.runBatch(ds, "INSERT INTO T_UQ (ID) VALUES (?)", 1, 2, 2, 3))
                .isInstanceOf(SQLException.class);

        assertThat(failures).singleElement().satisfies(f -> {
            assertThat(f.sql()).isEqualTo("INSERT INTO T_UQ (ID) VALUES (?)");
            assertThat(f.binds()).startsWith("batch");
        });
    }

    @Test
    void proxiesAreEqualToThemselves() throws SQLException {
        try (Connection c = ds.getConnection(); var st = c.prepareStatement("SELECT 1"); Connection other = raw.getConnection()) {
            assertThat(c).isEqualTo(c).hasSameHashCodeAs(c);
            assertThat(st).isEqualTo(st);
            assertThat(c).isNotEqualTo(other);
        }
    }
}
