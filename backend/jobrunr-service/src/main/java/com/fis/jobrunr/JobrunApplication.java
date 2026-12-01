package com.fis.jobrunr;

import com.fis.core.config.ComponentScanConfig;
import com.fis.file.config.FileStorageAutoConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * JobRun Service - Quản lý và điều phối các job trong hệ thống
 * 
 * @author FIS Team
 * @since 2025-10-07
 */
@SpringBootApplication
@Import({ComponentScanConfig.class, FileStorageAutoConfig.class})
@EnableAsync
@EnableScheduling
public class JobrunApplication {

    public static void main(String[] args) {
        SpringApplication.run(JobrunApplication.class, args);
    }
}
