package com.fis.logging.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * @author Phuc Vu Minh
 * @since 30/07/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "logging")
public class LoggingProperties {
    
    private Filter filter = new Filter();
    private Http http = new Http();
    private LogBus bus = new LogBus();
    
    @Data
    public static class Filter {
        /**
         * Whether to wrap requests/responses using ContentCaching wrappers.
         */
        private boolean useContentCaching = false;
    }
    
    @Data
    public static class Http {
        /**
         * Master switch to capture HTTP exchanges and publish events.
         * Default: {@code false}.
         */
        private boolean captureEnabled = false;
        
        /**
         * Whether to store HTTP request/response bodies.
         * If {@code false}, only metadata will be persisted.
         * Default: {@code true}.
         */
        private boolean storeBodies = true;
        
        /**
         * Maximum number of characters from request/response bodies
         * to persist in the database or brokers.
         * <p>
         * A value of {@code 0} means no truncation (full body is stored).
         * </p>
         * Default: {@code 0}.
         */
        private int maxBodyChars = 0;
        
        /**
         * Time-to-live for an in-flight request event (from request phase until response arrives).
         * Entries exceeding this duration will be evicted automatically by the cache.
         * Default: PT5M (5 minutes).
         */
        private Duration inflightTtl = Duration.ofMinutes(5);
        
        /**
         * Upper bound for in-flight entries to protect memory.
         * Set to 0 to disable the size cap (unbounded).
         * Default: 0.
         */
        private long inflightMaxSize = 0;
    }
    
    @Data
    public static class LogBus {
        /**
         * Master switch for creating a real bus.
         * Default: false.
         */
        private boolean enabled = false;
        
        /**
         * In-memory queue capacity (bounded to protect memory).
         * Default: 10000.
         */
        private int capacity = 10000;
        
        /**
         * Whether to publish REQUEST-phase events as well (useful for live tracing).
         * Default: {@code true}.
         */
        private boolean publishRequestPhase = true;
    }
}
