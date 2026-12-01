package com.fis.report;

import com.business.common.config.BcaCommonScanConfig;
import com.fis.approval.config.ApprovalScanConfig;
import com.fis.core.config.ComponentScanConfig;
import com.fis.bpm.client.config.BpmClientScanConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * Report service — phân hệ báo cáo động (Jasper): nhóm báo cáo, định nghĩa báo cáo,
 * template biến thể, tham số, nguồn dữ liệu (CSDL động / API), xuất trực tiếp và xuất nền.
 *
 * <p>Gộp từ repo {@code report-tool/report-backend} (2026-08-22). Hạ tầng tự chứa của bản gốc
 * ({@code com.fis.report.common.**}) đã được thay bằng {@code library:fis-*} — xem
 * {@code Rule/backend.md} §1, §14.</p>
 *
 * @since 2026-08-22
 */
@SpringBootApplication
@Import({ComponentScanConfig.class, BcaCommonScanConfig.class, BpmClientScanConfig.class,
        ApprovalScanConfig.class})
public class ReportServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReportServiceApplication.class, args);
    }
}
