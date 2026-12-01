package com.fis.bpm;

import com.fis.core.config.ComponentScanConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * @author Phuc Vu Minh
 * @since 13/09/2025
 */
@SpringBootApplication
@Import(ComponentScanConfig.class)
public class BpmServiceApplication {
    
    public static void main(String[] args) {
        SpringApplication.run(BpmServiceApplication.class, args);
    }
}
