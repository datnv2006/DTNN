package com.fis.report.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * Executor xử lý hàng đợi xuất offline SONG SONG (thay cho việc scheduler chạy tuần tự 1 luồng).
 * Kích thước lấy từ {@code report.offline.*}. Số job render đồng thời vẫn bị chặn thêm bởi
 * {@code report.execution.max-concurrent} (semaphore trong ReportExecutionService) để giữ RAM an toàn.
 */
@Configuration
public class OfflineExecutorConfig {

    @Value("${report.offline.core-pool-size:2}")
    private int corePoolSize;
    @Value("${report.offline.max-pool-size:4}")
    private int maxPoolSize;
    @Value("${report.offline.queue-capacity:2000}")
    private int queueCapacity;

    @Bean(name = "reportOfflineExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor reportOfflineExecutor() {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setCorePoolSize(corePoolSize);
        ex.setMaxPoolSize(maxPoolSize);
        ex.setQueueCapacity(queueCapacity);
        ex.setThreadNamePrefix("rpt-offline-");
        // Hàng đợi đầy → chạy trên luồng gọi (scheduler) thay vì loại bỏ job.
        ex.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        ex.setWaitForTasksToCompleteOnShutdown(true);
        ex.setAwaitTerminationSeconds(30);
        ex.initialize();
        return ex;
    }
}
