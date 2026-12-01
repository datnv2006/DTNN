package com.fis.core.config.async;

import com.fis.core.config.properties.ThreadingProperties;
import com.fis.core.constants.CoreBeanNames;
import com.fis.core.handler.LoggingAsyncExceptionHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * @author Phuc Vu Minh
 * @since 17/08/2025
 */
@EnableAsync
@Configuration
@RequiredArgsConstructor
public class AsyncConfig implements AsyncConfigurer {
    
    private final ThreadingProperties threadingProperties;
    
    @Primary
    @Bean(name = CoreBeanNames.CORE_TASK_EXECUTOR)
    public ThreadPoolTaskExecutor coreTaskExecutor() {
        return buildExecutor(threadingProperties.getAsync());
    }
    
    @Bean(name = CoreBeanNames.APP_TASK_EXECUTOR)
    @ConditionalOnProperty(
            prefix = "backend.threading.app-async",
            name = "enabled",
            havingValue = "true",
            matchIfMissing = true
    )
    public ThreadPoolTaskExecutor appTaskExecutor() {
        return buildExecutor(threadingProperties.getAppAsync());
    }
    
    @Override
    public Executor getAsyncExecutor() {
        return coreTaskExecutor();
    }
    
    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return new LoggingAsyncExceptionHandler();
    }
    
    private ThreadPoolTaskExecutor buildExecutor(ThreadingProperties.Pool cfg) {
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setThreadNamePrefix(cfg.getThreadNamePrefix());
        ex.setCorePoolSize(cfg.getCorePoolSize());
        ex.setMaxPoolSize(cfg.getMaxPoolSize());
        ex.setQueueCapacity(cfg.getQueueCapacity());
        ex.setKeepAliveSeconds(cfg.getKeepAliveSeconds());
        ex.setAllowCoreThreadTimeOut(cfg.isAllowCoreThreadTimeOut());
        ex.setWaitForTasksToCompleteOnShutdown(cfg.isWaitForTasksToCompleteOnShutdown());
        ex.setAwaitTerminationSeconds(cfg.getAwaitTerminationSeconds());
        ex.setTaskDecorator(new CoreTaskDecorator());
        ex.initialize();
        return ex;
    }
}
