package com.fis.audit.config;

import com.fis.audit.config.properties.AuditProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * Hạ tầng phía sinh sự kiện audit: đăng ký {@link AuditProperties} và thread pool riêng để publish
 * sự kiện <b>bất đồng bộ</b> (sau commit), tách khỏi luồng nghiệp vụ.
 *
 * <p>RejectedExecutionHandler = CallerRuns: khi quá tải thì chạy ngay trên luồng gọi (đã commit xong)
 * để không mất audit — đánh đổi chút latency thay vì rớt dữ liệu.</p>
 *
 * @since 30/06/2026
 */
@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(AuditProperties.class)
@ConditionalOnProperty(prefix = "audit", name = "enabled", havingValue = "true")
public class AuditAsyncConfig {

    public static final String EXECUTOR = "auditTaskExecutor";

    private final AuditProperties properties;

    @Bean(name = EXECUTOR)
    public ThreadPoolTaskExecutor auditTaskExecutor() {
        AuditProperties.Executor cfg = properties.getExecutor();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(cfg.getCorePoolSize());
        executor.setMaxPoolSize(cfg.getMaxPoolSize());
        executor.setQueueCapacity(cfg.getQueueCapacity());
        executor.setThreadNamePrefix(cfg.getThreadNamePrefix());
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(15);
        executor.initialize();
        return executor;
    }
}
