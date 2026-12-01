package com.fis.log;

import com.business.common.config.BcaCommonScanConfig;
import com.fis.core.config.ComponentScanConfig;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * Log service — nơi DUY NHẤT nhận log từ Kafka ghi MongoDB và mở API tra cứu.
 *
 * <p>Trước 2026-09-07 hai vai trò này nằm ở {@code category-service} (bật bằng 4 cờ
 * {@code audit.consumer.enabled}, {@code audit.api.enabled},
 * {@code logging.processor.kafka.consumer.enabled}, {@code logging.processor.api.enabled}).
 * Đã chuyển sang đây; 4 cờ bên đó phải là {@code false} — bật cả hai nơi thì Kafka chia partition
 * giữa 2 writer, mỗi bên ghi một phần mà KHÔNG báo lỗi.</p>
 *
 * <p>Không {@code @Import(BpmClientScanConfig.class)}: service này không gọi bpm-service.</p>
 */
@SpringBootApplication
@Import({ComponentScanConfig.class, BcaCommonScanConfig.class})
public class LogServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(LogServiceApplication.class, args);
    }
}
