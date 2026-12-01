package com.fis.core.config.properties;

import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * @author Phuc Vu Minh
 * @since 17/08/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "backend.threading")
public class ThreadingProperties {
    
    private Pool async = new Pool();
    private AppPool appAsync = new AppPool();
    
    @Data
    public static class Pool {
        /**
         * Core threads.
         */
        private int corePoolSize = 8;
        
        /**
         * Max threads.
         */
        private int maxPoolSize = 32;
        
        /**
         * Queue capacity.
         */
        private int queueCapacity = 1024;
        
        /**
         * Idle keep-alive (seconds).
         */
        private int keepAliveSeconds = 60;
        
        /**
         * Allow core threads to time out.
         */
        private boolean allowCoreThreadTimeOut = false;
        
        /**
         * Thread name prefix.
         */
        private String threadNamePrefix = "core-async-";
        
        /**
         * Wait for tasks to finish on shutdown.
         */
        private boolean waitForTasksToCompleteOnShutdown = true;
        
        /**
         * Shutdown wait time (seconds).
         */
        private int awaitTerminationSeconds = 30;
    }
    
    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class AppPool extends Pool {
        /**
         * Enable/disable the background executor bean.
         */
        private boolean enabled = true;
        
        public AppPool() {
            setThreadNamePrefix("app-async-");
        }
    }
}
