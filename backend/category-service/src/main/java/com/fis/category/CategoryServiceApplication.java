package com.fis.category;

import com.fis.bpm.client.config.BpmClientScanConfig;
import com.fis.core.config.ComponentScanConfig;
import com.business.common.config.BcaCommonScanConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * Category service — danh mục dùng chung (kho, hàng hóa, chứng từ, hồ sơ, AP_DOMAIN)
 *
 * @author system
 * @since 2026-08-04
 */
@SpringBootApplication
@Import({ComponentScanConfig.class, BcaCommonScanConfig.class, BpmClientScanConfig.class})
public class CategoryServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CategoryServiceApplication.class, args);
    }
}
