package com.fis.data.jdbc;

import com.fis.common.util.SqlErrorTexts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.datasource.DelegatingDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;
import java.util.function.Consumer;

/**
 * DataSource bọc ngoài pool (Hikari): mọi {@link Connection} trả ra đi qua {@link SqlErrorLoggingProxies}; câu SQL nào
 * Oracle ném lỗi thì ghi 1 dòng {@code SQL_ERROR <ORA> tại <dòng code> | sql=… | binds=…}.
 *
 * <p>Mức log WARN: proxy không biết tầng trên có cố ý bắt lỗi hay không (vd trùng khoá khi Kafka giao lại) — lỗi đi tới
 * API thì {@code GlobalExceptionHandler} ghi ERROR. Mã thường bị bắt có chủ đích ({@link #EXPECTED_CODES}, ORA-20xxx
 * do PL/SQL tự ném) chỉ ghi DEBUG.
 *
 * <p>{@code unwrap(HikariDataSource.class)} vẫn ra pool gốc (DelegatingDataSource) ⇒ metrics/health không đổi. Không
 * cài {@code close()}: Spring đóng pool trên bean GỐC; thêm {@code close()} ở đây là ai gọi nhầm sẽ đóng pool dùng chung.
 */
@Slf4j
public class SqlErrorLoggingDataSource extends DelegatingDataSource {

    /** Trùng khoá, khoá bản ghi bận (NOWAIT), FOR UPDATE SKIP/NOWAIT — code thường bắt rồi xử lý tiếp. */
    static final Set<String> EXPECTED_CODES = Set.of("ORA-00001", "ORA-00054", "ORA-30006");

    private final Consumer<SqlErrorLoggingProxies.SqlFailure> sink;
    private final SqlErrorLoggingProxies.Options options;

    public SqlErrorLoggingDataSource(DataSource target, SqlErrorLoggingProxies.Options options) {
        this(target, SqlErrorLoggingDataSource::logFailure, options);
    }

    SqlErrorLoggingDataSource(DataSource target, Consumer<SqlErrorLoggingProxies.SqlFailure> sink,
                              SqlErrorLoggingProxies.Options options) {
        super(target);
        this.sink = sink;
        this.options = options;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return SqlErrorLoggingProxies.wrap(obtainTargetDataSource().getConnection(), sink, options);
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return SqlErrorLoggingProxies.wrap(obtainTargetDataSource().getConnection(username, password), sink, options);
    }

    /** Ghi log 1 câu SQL chết — public để pool tự dựng ngoài Spring (vd report-service) dùng lại. */
    public static void logFailure(SqlErrorLoggingProxies.SqlFailure f) {
        boolean expected = EXPECTED_CODES.contains(f.code()) || f.code().startsWith("ORA-20");
        if (expected ? !log.isDebugEnabled() : !log.isWarnEnabled()) {
            return;
        }
        String line = "SQL_ERROR {} tại {} | db={} | sql={} | binds=[{}]";
        Object[] argv = {f.code(), f.location(), SqlErrorTexts.firstLine(f.error().getMessage()), f.sql(), f.binds()};
        if (expected) {
            log.debug(line, argv);
        } else {
            log.warn(line, argv);
        }
    }
}
