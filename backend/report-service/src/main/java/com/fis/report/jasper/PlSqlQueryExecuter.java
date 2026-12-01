package com.fis.report.jasper;

import lombok.extern.slf4j.Slf4j;
import net.sf.jasperreports.engine.JRDataSource;
import net.sf.jasperreports.engine.JRDataset;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JRResultSetDataSource;
import net.sf.jasperreports.engine.JRValueParameter;
import net.sf.jasperreports.engine.JasperReportsContext;
import net.sf.jasperreports.engine.query.JRAbstractQueryExecuter;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Chạy query {@code plsql} của template: {@code $P{x}} → {@code ?}, rồi giao cho {@link RefCursorCall}
 * (gọi procedure lấy cursor, hoặc SELECT thường nếu câu không phải {@code {call}}).
 */
@Slf4j
class PlSqlQueryExecuter extends JRAbstractQueryExecuter {

    private static final int FETCH_SIZE = 500;

    private final AtomicReference<RefCursorCall.QueryCursor> cursor = new AtomicReference<>();
    /** Gán ngay khi prepare (trước execute) để {@link #cancelQuery()} dừng được procedure đang chạy. */
    private final AtomicReference<Statement> statement = new AtomicReference<>();

    PlSqlQueryExecuter(JasperReportsContext context, JRDataset dataset,
                       Map<String, ? extends JRValueParameter> parameters) {
        super(context, dataset, parameters);
        parseQuery();
    }

    @Override
    protected String getParameterReplacement(String parameterName) {
        return "?";
    }

    @Override
    public JRDataSource createDatasource() throws JRException {
        Connection conn = (Connection) getParameterValue(JRParameter.REPORT_CONNECTION, true);
        if (conn == null) {
            // Cùng cách xử lý của JRJdbcQueryExecuter: subdataset không truyền connection thì không có dòng.
            log.warn("Query plsql không có REPORT_CONNECTION — trả nguồn dữ liệu rỗng");
            return null;
        }
        try {
            RefCursorCall.QueryCursor opened = RefCursorCall.open(conn, getQueryString(), getCollectedParameterNames(),
                    name -> getParameterValue(name, true), FETCH_SIZE, statement::set);
            cursor.set(opened);
            return RowTap.wrap(new JRResultSetDataSource(getJasperReportsContext(), opened.resultSet()),
                    dataset, getParameterValue(RowTap.PARAM, true));
        } catch (SQLException e) {
            throw new JRException("Chạy query plsql lỗi: " + e.getMessage(), e);
        }
    }

    @Override
    public void close() {
        RefCursorCall.QueryCursor open = cursor.get();
        if (open == null) {
            return;
        }
        try {
            open.close();
        } catch (SQLException e) {
            log.debug("Đóng cursor plsql lỗi: {}", e.getMessage());
        } finally {
            cursor.set(null);
            statement.set(null);
        }
    }

    @Override
    public boolean cancelQuery() throws JRException {
        Statement st = statement.get();
        if (st == null) {
            return false;
        }
        try {
            st.cancel();
            return true;
        } catch (SQLException e) {
            // Statement có thể vừa bị close() ở luồng fill — coi như đã dừng.
            log.debug("Huỷ query plsql: {}", e.getMessage());
            return false;
        }
    }
}
