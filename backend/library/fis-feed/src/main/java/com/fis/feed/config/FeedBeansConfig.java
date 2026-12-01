package com.fis.feed.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * Thread pool riêng đọc + ráp + đẩy sau commit. Hàng đợi CÓ TRẦN; đầy ⇒ {@link ThreadPoolExecutor.AbortPolicy} ném
 * {@code RejectedExecutionException} để {@code FeedService} ghi fallback (chỉ khoá) — TUYỆT ĐỐI không CallerRuns: Kafka
 * sập mà chạy feed trên luồng HTTP (trong afterCommit) là treo cả service (rà bảo mật A1).
 */
@Configuration
@EnableConfigurationProperties(FeedProperties.class)
public class FeedBeansConfig {

    public static final String EXECUTOR = "feedTaskExecutor";

    @Bean(name = EXECUTOR)
    public ThreadPoolTaskExecutor feedTaskExecutor(FeedProperties properties) {
        FeedProperties.Executor cfg = properties.getExecutor();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(cfg.getCorePoolSize());
        executor.setMaxPoolSize(cfg.getMaxPoolSize());
        executor.setQueueCapacity(cfg.getQueueCapacity());
        executor.setThreadNamePrefix(cfg.getThreadNamePrefix());
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(15);
        executor.initialize();
        return executor;
    }
}
