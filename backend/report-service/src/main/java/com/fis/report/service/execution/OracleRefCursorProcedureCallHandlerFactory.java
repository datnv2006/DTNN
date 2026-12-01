package com.fis.report.service.execution;

import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.query.ProcedureCallHandler;
import net.sf.jasperreports.engine.query.ProcedureCallHandlerFactory;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class OracleRefCursorProcedureCallHandlerFactory implements ProcedureCallHandlerFactory {

    @Override
    public ProcedureCallHandler createProcedureCallHandler() throws JRException {
        return new OracleRefCursorProcedureCallHandler();
    }

    private static final class OracleRefCursorProcedureCallHandler implements ProcedureCallHandler {

        private CallableStatement statement;
        private int cursorParameterIndex = -1;

        @Override
        public boolean isHandling(Connection connection, String queryString) {
            if (queryString == null || !queryString.stripLeading().regionMatches(true, 0, "{call", 0, 5)) {
                return false;
            }
            int parameterCount = 0;
            for (int i = 0; i < queryString.length(); i++) {
                if (queryString.charAt(i) == '?') {
                    parameterCount++;
                }
            }
            cursorParameterIndex = parameterCount;
            return parameterCount > 0;
        }

        @Override
        public void init(CallableStatement callableStatement) {
            statement = callableStatement;
        }

        @Override
        public boolean setParameterValue(int parameterIndex, Class<?> parameterType, Object parameterValue)
                throws SQLException {
            if (parameterIndex != cursorParameterIndex) {
                return false;
            }
            statement.registerOutParameter(parameterIndex, ReportQueryExecutor.ORACLE_REF_CURSOR_SQL_TYPE);
            return true;
        }

        @Override
        public ResultSet execute() throws SQLException {
            if (cursorParameterIndex < 0) {
                throw new SQLException("Stored procedure query must declare a java.sql.ResultSet cursor parameter");
            }
            statement.execute();
            return (ResultSet) statement.getObject(cursorParameterIndex);
        }
    }
}
