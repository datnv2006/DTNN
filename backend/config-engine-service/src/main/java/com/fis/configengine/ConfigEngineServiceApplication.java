package com.fis.configengine;
import com.fis.approval.config.ApprovalScanConfig;
import com.fis.bpm.client.config.BpmClientScanConfig;
import com.fis.core.config.ComponentScanConfig;
import com.business.common.config.BcaCommonScanConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * Config engine service — gộp 2026-09-29 (inout-service = import-service + export-service):
 * chứng từ nhập/xuất hàng + biên bản chất lượng. Từ 2026-10-08 dùng thêm luồng ký duyệt chung
 * của {@code library/fis-approval}.
 *
 * @author system
 * @since 2026-08-04
 */
@SpringBootApplication
@Import({ComponentScanConfig.class, BcaCommonScanConfig.class, BpmClientScanConfig.class,
        ApprovalScanConfig.class})
public class ConfigEngineServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConfigEngineServiceApplication.class, args);
    }
}
