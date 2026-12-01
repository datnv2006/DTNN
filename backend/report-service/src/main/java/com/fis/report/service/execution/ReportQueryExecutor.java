package com.fis.report.service.execution;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

final class ReportQueryExecutor {

    static final String REF_CURSOR_PARAMETER = "ORACLE_REF_CURSOR";
    // Oracle JDBC represents SYS_REFCURSOR with OracleTypes.CURSOR (-10).
    static final int ORACLE_REF_CURSOR_SQL_TYPE = -10;

    private ReportQueryExecutor() {
    }

    static void execute(Connection connection, String sql, List<String> binds,
                        Map<String, Object> params, ResultSetHandler handler) throws SQLException {
        if (isProcedureCall(sql)) {
            executeProcedure(connection, sql, binds, params, handler);
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setFetchSize(1000);
            bindInputs(statement, binds, params, binds.size());
            try (ResultSet resultSet = statement.executeQuery()) {
                handler.handle(resultSet);
            }
        }
    }

    private static void executeProcedure(Connection connection, String sql, List<String> binds,
                                         Map<String, Object> params, ResultSetHandler handler) throws SQLException {
        int cursorIndex = binds.size();
        if (cursorIndex == 0 || !REF_CURSOR_PARAMETER.equalsIgnoreCase(binds.get(cursorIndex - 1))) {
            throw new SQLException("Stored procedure query must bind ORACLE_REF_CURSOR as its last parameter");
        }

        try (CallableStatement statement = connection.prepareCall(sql)) {
            statement.setFetchSize(1000);
            bindInputs(statement, binds, params, cursorIndex - 1);
            statement.registerOutParameter(cursorIndex, ORACLE_REF_CURSOR_SQL_TYPE);
            statement.execute();
            try (ResultSet resultSet = statement.getObject(cursorIndex, ResultSet.class)) {
                if (resultSet == null) {
                    throw new SQLException("Stored procedure returned a null ORACLE_REF_CURSOR");
                }
                handler.handle(resultSet);
            }
        }
    }

    private static void bindInputs(PreparedStatement statement, List<String> binds,
                                   Map<String, Object> params, int count) throws SQLException {
        for (int i = 0; i < count; i++) {
            bindParameter(statement, i + 1, params.get(binds.get(i)));
        }
    }

    static void bindParameter(PreparedStatement statement, int index, Object value) throws SQLException {
        switch (value) {
            case null -> statement.setObject(index, null);
            case Timestamp timestamp -> statement.setTimestamp(index, timestamp);
            case java.sql.Date date -> statement.setDate(index, date);
            case LocalDate date -> statement.setDate(index, java.sql.Date.valueOf(date));
            case LocalDateTime dateTime -> statement.setTimestamp(index, Timestamp.valueOf(dateTime));
            case Instant instant -> statement.setTimestamp(index, Timestamp.from(instant));
            case OffsetDateTime dateTime -> statement.setObject(index, dateTime);
            default -> statement.setObject(index, value);
        }
    }

    private static boolean isProcedureCall(String sql) {
        return sql != null && sql.stripLeading().regionMatches(true, 0, "{call", 0, 5);
    }

    @FunctionalInterface
    interface ResultSetHandler {
        void handle(ResultSet resultSet) throws SQLException;
    }
}
