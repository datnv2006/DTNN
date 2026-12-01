package com.fis.report.jasper;

import net.sf.jasperreports.engine.JRDataSource;
import net.sf.jasperreports.engine.JRDataset;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRValueParameter;
import net.sf.jasperreports.engine.JasperReportsContext;
import net.sf.jasperreports.engine.query.JRJdbcQueryExecuter;
import net.sf.jasperreports.engine.query.JRJdbcQueryExecuterFactory;
import net.sf.jasperreports.engine.query.JRQueryExecuter;

import java.util.Arrays;
import java.util.Map;

/**
 * Executer {@code sql} mặc định của Jasper + khả năng nghe dòng ({@link RowTap}). Đăng ký đè
 * {@code net.sf.jasperreports.query.executer.factory.sql} trong {@code jasperreports.properties}.
 * Không truyền {@link RowTap#PARAM} thì chạy y hệt bản gốc.
 */
public class TappingJdbcQueryExecuterFactory extends JRJdbcQueryExecuterFactory {

    @Override
    public Object[] getBuiltinParameters() {
        // Jasper 7 trả null (executer sql gốc không có tham số built-in) — không chặn là vỡ MỌI template sql.
        Object[] base = super.getBuiltinParameters();
        if (base == null) {
            base = new Object[0];
        }
        Object[] all = Arrays.copyOf(base, base.length + 2);
        all[base.length] = RowTap.PARAM;
        all[base.length + 1] = Object.class;
        return all;
    }

    @Override
    public JRQueryExecuter createQueryExecuter(JasperReportsContext context, JRDataset dataset,
                                               Map<String, ? extends JRValueParameter> parameters) {
        return new JRJdbcQueryExecuter(context, dataset, parameters) {
            @Override
            public JRDataSource createDatasource() throws JRException {
                return RowTap.wrap(super.createDatasource(), dataset, getParameterValue(RowTap.PARAM, true));
            }
        };
    }
}
