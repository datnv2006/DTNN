package com.fis.logging.processor.config;

import com.fis.logging.processor.config.properties.LoggingProcessorProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * @author Phuc Vu Minh
 * @since 20/11/2025
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class LoggingProcessorConfig {
    
    private final LoggingProcessorProperties properties;
    
    /**
     * Dedicated executor for logging DB operations.
     */
    @Bean(name = "loggingDbExecutor")
    @ConditionalOnProperty(
            prefix = "logging.processor.db.executor",
            name = "enabled",
            havingValue = "true",
            matchIfMissing = true
    )
    public Executor loggingDbExecutor() {
        LoggingProcessorProperties.Db.DbExecutor cfg = properties.getDb().getExecutor();
        
        ThreadPoolTaskExecutor executor = getThreadPoolTaskExecutor(cfg);
        
        log.info(
                "Initialized loggingDbExecutor: corePoolSize={}, maxPoolSize={}, queueCapacity={}",
                executor.getCorePoolSize(),
                executor.getMaxPoolSize(),
                cfg.getQueueCapacity()
        );
        
        return executor;
    }
    
    // region Helpers
    
    @NotNull
    private static ThreadPoolTaskExecutor getThreadPoolTaskExecutor(LoggingProcessorProperties.Db.DbExecutor cfg) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(1, cfg.getCorePoolSize()));
        executor.setMaxPoolSize(Math.max(cfg.getCorePoolSize(), cfg.getMaxPoolSize()));
        executor.setQueueCapacity(Math.max(0, cfg.getQueueCapacity()));
        executor.setKeepAliveSeconds((int) cfg.getKeepAlive().getSeconds());
        executor.setThreadNamePrefix(cfg.getThreadNamePrefix());
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
    
    // endregion
}
