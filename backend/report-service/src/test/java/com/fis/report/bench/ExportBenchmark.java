package com.fis.report.bench;

import net.sf.jasperreports.engine.JRDataSource;
import net.sf.jasperreports.engine.JRField;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.export.HtmlExporter;
import net.sf.jasperreports.engine.export.JRCsvExporter;
import net.sf.jasperreports.engine.export.ooxml.JRDocxExporter;
import net.sf.jasperreports.engine.export.ooxml.JRXlsxExporter;
import net.sf.jasperreports.engine.fill.JRSwapFileVirtualizer;
import net.sf.jasperreports.engine.util.JRSwapFile;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleHtmlExporterOutput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import net.sf.jasperreports.export.SimpleWriterExporterOutput;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Benchmark đo peak heap khi fill + export báo cáo Jasper, phục vụ đánh giá tối ưu RAM.
 *
 * <p>Chạy: {@code ./gradlew benchExport -Pargs="XLSX 100000 off heap" -Pxmx=512m}</p>
 * <p>args = {@code <FORMAT> <ROWS> <VIRTUALIZER:on|off> <OUTPUT:heap|file>}</p>
 * <p>In ra 1 dòng bắt đầu bằng {@code BENCHRESULT,} để script gom kết quả.</p>
 *
 * Dùng nguồn dữ liệu SINH TẠI CHỖ (streaming O(1) bộ nhớ) để cô lập phần RAM do chính Jasper
 * giữ (JasperPrint + exporter), không lẫn bộ nhớ của tập dữ liệu.
 */
public final class ExportBenchmark {

    private static final int COLS = 8;
    private static final String PAD = "..............."; // độn cho ô có độ dài thực tế

    public static void main(String[] args) throws Exception {
        String format = arg(args, 0, "PDF").toUpperCase();
        int rows = Integer.parseInt(arg(args, 1, "10000"));
        boolean virtualizer = "on".equalsIgnoreCase(arg(args, 2, "off"));
        String output = arg(args, 3, "heap").toLowerCase(); // heap | file

        // SXSSF: bỏ qua Jasper hoàn toàn — ghi thẳng dữ liệu ra Excel streaming (RAM ~ hằng số).
        if ("SXSSF".equals(format)) {
            System.gc();
            sleep(300);
            resetHeapPeak();
            long t = System.nanoTime();
            String st = "OK";
            long ob = 0;
            try {
                ob = exportSxssf(rows);
            } catch (Throwable th) {
                st = (th instanceof OutOfMemoryError) ? "OOM" : "ERR:" + rootMsg(th);
            }
            System.out.printf("BENCHRESULT,SXSSF,%d,%s,file,%d,%d,%d,%s%n",
                    rows, "novirt", heapPeakBytes() / (1024 * 1024),
                    (System.nanoTime() - t) / 1_000_000, ob / 1024, st);
            return;
        }

        JasperReport report = JasperCompileManager.compileReport(
                new ByteArrayInputStream(buildJrxml().getBytes(StandardCharsets.UTF_8)));

        // Ổn định heap + reset đỉnh trước khi đo.
        System.gc();
        sleep(300);
        resetHeapPeak();

        long t0 = System.nanoTime();
        String status = "OK";
        long outBytes = 0;
        JRSwapFileVirtualizer virt = null;
        try {
            Map<String, Object> params = new HashMap<>();
            if (virtualizer) {
                File dir = new File(System.getProperty("java.io.tmpdir"), "rpt-bench-swap");
                dir.mkdirs();
                JRSwapFile swap = new JRSwapFile(dir.getAbsolutePath(), 4096, 100);
                // Giữ tối đa 50 phần tử (trang ảo) trong RAM, phần còn lại swap ra đĩa.
                virt = new JRSwapFileVirtualizer(50, swap, true);
                params.put(JRParameter.REPORT_VIRTUALIZER, virt);
            }

            JasperPrint print = JasperFillManager.fillReport(report, params, new SyntheticDataSource(rows));
            outBytes = export(print, format, output);
        } catch (Throwable t) {
            status = (t instanceof OutOfMemoryError) ? "OOM" : "ERR:" + rootMsg(t);
        } finally {
            if (virt != null) {
                virt.cleanup();
            }
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        long peakMb = heapPeakBytes() / (1024 * 1024);

        System.out.printf(
                "BENCHRESULT,%s,%d,%s,%s,%d,%d,%d,%s%n",
                format, rows, virtualizer ? "virt" : "novirt", output,
                peakMb, ms, outBytes / 1024, status);
    }

    /** Xuất báo cáo; output=heap → giữ cả file trong byte[] (như code hiện tại); file → stream ra đĩa. */
    private static long export(JasperPrint print, String format, String output) throws Exception {
        File tmp = File.createTempFile("rpt-bench-", "." + format.toLowerCase());
        tmp.deleteOnExit();
        try {
            if ("heap".equals(output)) {
                byte[] content = exportToBytes(print, format);
                try (OutputStream os = new BufferedOutputStream(new FileOutputStream(tmp))) {
                    os.write(content); // ghi ra để mô phỏng lưu file, nhưng đỉnh RAM đã tính ở byte[]
                }
                return content.length;
            }
            // file: stream thẳng ra đĩa, không dựng byte[] toàn bộ
            try (OutputStream os = new BufferedOutputStream(new FileOutputStream(tmp))) {
                exportToStream(print, format, os);
            }
            return tmp.length();
        } finally {
            tmp.delete();
        }
    }

    private static byte[] exportToBytes(JasperPrint print, String format) throws Exception {
        if ("PDF".equals(format)) {
            return JasperExportManager.exportReportToPdf(print);
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        exportToStream(print, format, baos);
        return baos.toByteArray();
    }

    private static void exportToStream(JasperPrint print, String format, OutputStream os) throws Exception {
        switch (format) {
            case "PDF" -> JasperExportManager.exportReportToPdfStream(print, os);
            case "XLSX", "XLS" -> {
                JRXlsxExporter e = new JRXlsxExporter();
                e.setExporterInput(new SimpleExporterInput(print));
                e.setExporterOutput(new SimpleOutputStreamExporterOutput(os));
                e.exportReport();
            }
            case "DOCX" -> {
                JRDocxExporter e = new JRDocxExporter();
                e.setExporterInput(new SimpleExporterInput(print));
                e.setExporterOutput(new SimpleOutputStreamExporterOutput(os));
                e.exportReport();
            }
            case "CSV" -> {
                JRCsvExporter e = new JRCsvExporter();
                e.setExporterInput(new SimpleExporterInput(print));
                e.setExporterOutput(new SimpleWriterExporterOutput(os, StandardCharsets.UTF_8.name()));
                e.exportReport();
            }
            case "HTML" -> {
                HtmlExporter e = new HtmlExporter();
                e.setExporterInput(new SimpleExporterInput(print));
                e.setExporterOutput(new SimpleHtmlExporterOutput(os));
                e.exportReport();
            }
            default -> throw new IllegalArgumentException("Format không hỗ trợ: " + format);
        }
    }

    /** Xuất Excel bằng SXSSF (streaming POI): giữ tối đa 100 dòng trong RAM, phần còn lại swap ra đĩa tạm. */
    private static long exportSxssf(int rows) throws Exception {
        File tmp = File.createTempFile("rpt-sxssf-", ".xlsx");
        tmp.deleteOnExit();
        SXSSFWorkbook wb = new SXSSFWorkbook(100); // window 100 dòng
        wb.setCompressTempFiles(true);
        try {
            SXSSFSheet sheet = wb.createSheet("data");
            for (int r = 0; r < rows; r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < COLS; c++) {
                    row.createCell(c).setCellValue("Row " + r + " c" + (c + 1) + " " + PAD);
                }
            }
            try (OutputStream os = new BufferedOutputStream(new FileOutputStream(tmp))) {
                wb.write(os);
            }
            return tmp.length();
        } finally {
            wb.dispose(); // xóa file tạm của SXSSF
            wb.close();
            tmp.delete();
        }
    }

    /** JRXML Jasper 7 (không namespace, element kind=...). Không query — dữ liệu do JRDataSource cấp. */
    private static String buildJrxml() {
        StringBuilder fields = new StringBuilder();
        StringBuilder detail = new StringBuilder();
        int w = 100;
        for (int i = 1; i <= COLS; i++) {
            fields.append("  <field name=\"c").append(i).append("\" class=\"java.lang.String\"/>\n");
            int x = (i - 1) * w;
            detail.append("      <element kind=\"textField\" x=\"").append(x)
                    .append("\" y=\"0\" width=\"").append(w).append("\" height=\"16\">")
                    .append("<expression><![CDATA[$F{c").append(i).append("}]]></expression></element>\n");
        }
        int pageWidth = COLS * w + 40;
        return "<jasperReport name=\"bench\" language=\"java\""
                + " pageWidth=\"" + pageWidth + "\" pageHeight=\"595\""
                + " columnWidth=\"" + (pageWidth - 40) + "\""
                + " leftMargin=\"20\" rightMargin=\"20\" topMargin=\"20\" bottomMargin=\"20\">\n"
                + fields
                + "  <detail>\n    <band height=\"16\">\n" + detail + "    </band>\n  </detail>\n"
                + "</jasperReport>\n";
    }

    /** Nguồn dữ liệu sinh tại chỗ — không giữ list trong RAM (đo đúng phần Jasper giữ). */
    private static final class SyntheticDataSource implements JRDataSource {
        private final int total;
        private int cur = -1;

        SyntheticDataSource(int total) {
            this.total = total;
        }

        @Override
        public boolean next() {
            cur++;
            return cur < total;
        }

        @Override
        public Object getFieldValue(JRField field) {
            return "Row " + cur + " " + field.getName() + " " + PAD;
        }
    }

    // ---- đo peak heap qua MemoryPoolMXBean (tổng đỉnh các pool HEAP; xấp xỉ, đủ để so sánh) ----
    private static void resetHeapPeak() {
        for (MemoryPoolMXBean p : ManagementFactory.getMemoryPoolMXBeans()) {
            if (p.getType() == MemoryType.HEAP) {
                p.resetPeakUsage();
            }
        }
    }

    private static long heapPeakBytes() {
        long peak = 0;
        for (MemoryPoolMXBean p : ManagementFactory.getMemoryPoolMXBeans()) {
            if (p.getType() == MemoryType.HEAP && p.getPeakUsage() != null) {
                peak += p.getPeakUsage().getUsed();
            }
        }
        return peak;
    }

    private static String arg(String[] a, int i, String def) {
        return (a != null && a.length > i && a[i] != null && !a[i].isBlank()) ? a[i] : def;
    }

    private static String rootMsg(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null && c.getCause() != c) {
            c = c.getCause();
        }
        String m = c.getMessage();
        return (m == null ? c.getClass().getSimpleName() : m).replace(',', ';').replace('\n', ' ');
    }

    /** Chờ cố định để GC/heap ổn định trước khi đo — không có điều kiện nào để poll. */
    private static void sleep(long ms) {
        try {
            org.awaitility.Awaitility.await().pollDelay(java.time.Duration.ofMillis(ms)).until(() -> true);
        } catch (org.awaitility.core.ConditionTimeoutException ignored) {
            // không xảy ra: điều kiện luôn đúng
        }
    }

    private ExportBenchmark() {
    }
}
