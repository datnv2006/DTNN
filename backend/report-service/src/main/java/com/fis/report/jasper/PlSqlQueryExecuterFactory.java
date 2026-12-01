package com.fis.report.jasper;

import net.sf.jasperreports.engine.JRDataset;
import net.sf.jasperreports.engine.JRValueParameter;
import net.sf.jasperreports.engine.JasperReportsContext;
import net.sf.jasperreports.engine.query.AbstractQueryExecuterFactory;
import net.sf.jasperreports.engine.query.JRQueryExecuter;

import java.util.Map;

/**
 * Factory cho {@code <query language="plsql">} — đăng ký trong {@code jasperreports.properties}.
 * Khai sẵn tham số {@link RefCursorCall#CURSOR_PARAM} nên template không phải tự khai.
 */
public class PlSqlQueryExecuterFactory extends AbstractQueryExecuterFactory {

    private static final Object[] BUILTIN_PARAMETERS = {
        RefCursorCall.CURSOR_PARAM, java.sql.ResultSet.class,
        RowTap.PARAM, Object.class,
    };

    @Override
    public Object[] getBuiltinParameters() {
        return BUILTIN_PARAMETERS;
    }

    @Override
    public JRQueryExecuter createQueryExecuter(JasperReportsContext context, JRDataset dataset,
                                               Map<String, ? extends JRValueParameter> parameters) {
        return new PlSqlQueryExecuter(context, dataset, parameters);
    }

    @Override
    public boolean supportsQueryParameterType(String className) {
        return true;
    }
}
