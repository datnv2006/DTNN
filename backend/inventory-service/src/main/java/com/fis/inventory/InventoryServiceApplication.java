package com.fis.inventory;

import com.fis.approval.config.ApprovalScanConfig;
import com.fis.bpm.client.config.BpmClientScanConfig;
import com.fis.core.config.ComponentScanConfig;
import com.business.common.config.BcaCommonScanConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * Control quality service — kiem tra/kiem nghiem chat luong
 *
 * @author system
 * @since 2026-08-04
 */
@SpringBootApplication
@Import({ComponentScanConfig.class, BcaCommonScanConfig.class, BpmClientScanConfig.class,
        ApprovalScanConfig.class})
public class InventoryServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(InventoryServiceApplication.class, args);
    }
}
