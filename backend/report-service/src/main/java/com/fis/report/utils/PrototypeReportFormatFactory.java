package com.fis.report.utils;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;

import net.sf.jasperreports.engine.util.DefaultFormatFactory;

/**
 * Định dạng số của mẫu báo cáo theo prototype ({@code Number(n).toLocaleString('en-US', {maximumFractionDigits: 4})}):
 * phân nhóm nghìn bằng dấu phẩy, phần thập phân bằng dấu chấm, làm tròn nửa lên.
 *
 * <p>Mẫu khai {@code formatFactoryClass="com.fis.report.utils.PrototypeReportFormatFactory"} để số không đổi theo
 * locale của JVM chạy report-service (container và máy DEV khác locale ⇒ cùng mẫu ra {@code 1.234,5} hoặc
 * {@code 1,234.5}). Ngày giữ nguyên cách của Jasper.</p>
 */
public class PrototypeReportFormatFactory extends DefaultFormatFactory {

    private static final DecimalFormatSymbols SYMBOLS = DecimalFormatSymbols.getInstance(Locale.US);

    @Override
    public NumberFormat createNumberFormat(String pattern, Locale locale) {
        if (pattern == null || pattern.isBlank()) {
            return super.createNumberFormat(pattern, Locale.US); // không có pattern: Jasper in toString() như mặc định
        }
        DecimalFormat format = new DecimalFormat(pattern, SYMBOLS);
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format;
    }
}
