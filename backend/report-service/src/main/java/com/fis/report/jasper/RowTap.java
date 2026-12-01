package com.fis.report.jasper;

import net.sf.jasperreports.engine.JRDataSource;
import net.sf.jasperreports.engine.JRDataset;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRField;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * "Nghe" từng dòng của dataset CHÍNH trong lúc Jasper fill — để chép số liệu bản báo cáo
 * ({@code REPORT_INSTANCE_ATTR}) mà query chỉ chạy MỘT lần (trước 08/10: chạy 2 lần, 1 lần JDBC để chép
 * + 1 lần Jasper để ra PDF ⇒ query 1 phút thành 2 phút, và 2 lần có thể ra số khác nhau).
 *
 * <p>Truyền {@link Handler} qua tham số fill {@link #PARAM}. Tham số này là BUILT-IN của query executer
 * ({@code plsql}, {@code sql}) nên template không phải khai. Dataset con không nhận giá trị (datasetRun không
 * truyền) ⇒ không bị nghe. Không truyền ⇒ không bọc gì, hành vi y như cũ.</p>
 *
 * <p>Dòng = giá trị các {@code <field>} khai trong template, theo TÊN field, đọc ngay sau {@code next()} —
 * tức trước {@code filterExpression}/{@code sortField} của Jasper (giống cách chép cũ).</p>
 */
public final class RowTap {

    /** Tên tham số fill mang {@link Handler}. */
    public static final String PARAM = "FIS_ROW_TAP";

    private RowTap() {
    }

    /** Nhận một dòng: {@code rowNo} từ 1, {@code row} = tên field → giá trị. */
    @FunctionalInterface
    public interface Handler {
        void accept(int rowNo, Map<String, Object> row) throws SQLException, JRException;
    }

    /** Bọc nguồn dữ liệu nếu tham số {@link #PARAM} có giá trị; không thì trả nguyên. */
    public static JRDataSource wrap(JRDataSource source, JRDataset dataset, Object tap) {
        if (source == null || !(tap instanceof Handler handler)) {
            return source;
        }
        JRField[] fields = dataset.getFields();
        return new Tapping(source, fields == null ? new JRField[0] : fields, handler);
    }

    private static final class Tapping implements JRDataSource {
        private final JRDataSource delegate;
        private final JRField[] fields;
        private final Handler handler;
        private int rowNo;

        Tapping(JRDataSource delegate, JRField[] fields, Handler handler) {
            this.delegate = delegate;
            this.fields = fields;
            this.handler = handler;
        }

        @Override
        public boolean next() throws JRException {
            if (!delegate.next()) {
                return false;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            for (JRField field : fields) {
                row.put(field.getName(), delegate.getFieldValue(field));
            }
            try {
                handler.accept(++rowNo, row);
            } catch (JRException e) {
                throw e;
            } catch (Exception e) {
                throw new JRException("Ghi số liệu dòng " + rowNo + " lỗi: " + e.getMessage(), e);
            }
            return true;
        }

        @Override
        public Object getFieldValue(JRField field) throws JRException {
            return delegate.getFieldValue(field);
        }
    }
}
