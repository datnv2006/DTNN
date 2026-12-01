package com.fis.report.bench;

import com.fis.report.jasper.RowTap;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;

import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.text.SimpleDateFormat;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Compile + fill 1 file .jrxml vào CSDL thật rồi xuất PDF — kiểm template (kể cả {@code plsql}) không cần deploy.
 *
 * <pre>./gradlew :report-service:fillJrxml -Pargs="mau.jrxml out.pdf jdbc:oracle:thin:@host:1521/orcl user pass p_X=1 p_D=01/01/2026"</pre>
 * Tham số ép theo class khai trong template: Long/Integer/Double/Boolean/Date (dd/MM/yyyy), còn lại String.
 */
public final class FillJrxmlCheck {

    private FillJrxmlCheck() {
    }

    public static void main(String[] a) throws Exception {
        if (a.length < 5) {
            System.out.println("Dung: <jrxml> <out.pdf> <url> <user> <pass> [ten=gia_tri ...]");
            return;
        }
        JasperReport report;
        try (FileInputStream in = new FileInputStream(a[0])) {
            report = JasperCompileManager.compileReport(in);
        }
        Map<String, Object> params = new HashMap<>();
        for (int i = 5; i < a.length; i++) {
            String[] kv = a[i].split("=", 2);
            params.put(kv[0], convert(report, kv[0], kv.length > 1 ? kv[1] : null));
        }
        // Nghe dòng như lúc Lập báo cáo (RowTap) — in số dòng sẽ chép vào REPORT_INSTANCE_ATTR.
        AtomicInteger tapped = new AtomicInteger();
        params.put(RowTap.PARAM, (RowTap.Handler) (rowNo, row) -> tapped.incrementAndGet());
        try (Connection conn = DriverManager.getConnection(a[2], a[3], a[4])) {
            long t0 = System.nanoTime();
            JasperPrint print = JasperFillManager.fillReport(report, params, conn);
            long ms = (System.nanoTime() - t0) / 1_000_000;
            JasperExportManager.exportReportToPdfFile(print, a[1]);
            System.out.printf("OK %s: %d trang, %d byte, %d dòng nghe được, fill %d ms%n", report.getName(),
                    print.getPages().size(), Files.size(Path.of(a[1])), tapped.get(), ms);
        }
    }

    private static Object convert(JasperReport report, String name, String value) throws Exception {
        if (value == null || value.isEmpty()) {
            return null;
        }
        String cls = "java.lang.String";
        for (JRParameter p : report.getParameters()) {
            if (p.getName().equals(name)) {
                cls = p.getValueClassName();
            }
        }
        return switch (cls) {
            case "java.lang.Long" -> Long.valueOf(value);
            case "java.lang.Integer" -> Integer.valueOf(value);
            case "java.lang.Double" -> Double.valueOf(value);
            case "java.lang.Boolean" -> Boolean.valueOf(value);
            case "java.util.Date" -> new SimpleDateFormat("dd/MM/yyyy").parse(value);
            default -> value;
        };
    }
}
