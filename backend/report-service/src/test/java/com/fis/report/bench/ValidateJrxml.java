package com.fis.report.bench;

import net.sf.jasperreports.engine.DefaultJasperReportsContext;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.JasperReportsContext;
import net.sf.jasperreports.engine.xml.ReportLoader;

import java.io.File;
import java.util.List;

/**
 * Kiểm 1 file {@code .jrxml} ngoại tuyến, không cần chạy service.
 *
 * <pre>./gradlew :report-service:validateJrxml -Pargs="duong/dan/bao-cao.jrxml"</pre>
 *
 * <p>Lý do tồn tại: {@code JasperCompileManager.compileReport} ném
 * {@code JRException("Unable to load report")} <b>không kèm cause</b> cho mọi file không nạp được —
 * không có dòng, không có cột, không có lý do. Class này gọi thẳng và in nguyên chuỗi cause của
 * Jackson, ra được đúng {@code line}/{@code column} và tên field sai.</p>
 *
 * <p><b>Bẫy JasperReports 7:</b> JR7 thay digester bằng Jackson và <b>đổi hẳn định dạng JRXML</b>.
 * File JR6 không nạp được, biểu hiện chính là lỗi cụt trên. Hai khác biệt gặp ngay:</p>
 * <ul>
 *   <li>Thẻ gốc {@code <jasperReport>} phải <b>KHÔNG có namespace</b> —
 *       {@code JacksonReportLoader.detectRootElement} bỏ qua file có {@code xmlns} không rỗng, nên
 *       loader trả {@code Optional.empty()} và JR báo "Unable to load report" y như file hỏng.</li>
 *   <li>Tên phần tử đổi: {@code queryString} → {@code query},
 *       {@code parameterDescription} → {@code description}, …</li>
 * </ul>
 *
 * <p>Số {@link ReportLoader} in ra đầu tiên chỉ để loại trừ trường hợp classpath thiếu loader.</p>
 */
public final class ValidateJrxml {

    private ValidateJrxml() {
    }

    public static void main(String[] args) throws Exception {
        JasperReportsContext ctx = DefaultJasperReportsContext.getInstance();
        List<ReportLoader> loaders = ctx.getExtensions(ReportLoader.class);
        System.out.println("ReportLoader dang ky: " + loaders.size()
                + (loaders.isEmpty() ? "  <-- THIEU jasperreports-metadata tren classpath!" : ""));
        for (ReportLoader l : loaders) {
            System.out.println("  - " + l.getClass().getName());
        }
        if (args.length == 0) {
            System.out.println("(khong truyen duong dan .jrxml — chi kiem tra extension)");
            return;
        }
        try {
            JasperReport report = JasperCompileManager.compileReport(new File(args[0]).getAbsolutePath());
            System.out.println("OK: " + report.getName()
                    + " | " + report.getParameters().length + " tham so"
                    + " | " + report.getFields().length + " field");
        } catch (Exception e) {
            System.out.println("LOI: " + e);
            e.printStackTrace(System.out);
            System.exit(1);
        }
    }
}
