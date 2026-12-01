package com.fis.cache.config.properties;

import com.fis.cache.constants.CacheConstants;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 23/08/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "cache")
public class CacheProperties {
    
    /**
     * Which engine becomes the application {@code @Primary} CacheManager when both Redis and
     * InMem managers are enabled. Default is {@link Primary#IN_MEM} for lower latency.
     */
    private Primary primary = Primary.IN_MEM;
    
    /**
     * Optional cache names to pre-create on supported managers.
     * If absent, caches are created on first use.
     */
    private List<String> cacheNames;
    
    /**
     * Whether to use key prefix. Default: {@code true}.
     */
    private boolean useKeyPrefix = true;
    
    /**
     * Optional key prefix string.
     * Example: {@code "fis"} resulting keys: {@code "fis::cacheName::key"}.
     */
    private String keyPrefix;
    
    /**
     * Key separator used in cache prefixes.
     */
    private String keySeparator = "::";
    
    /**
     * Redis settings.
     */
    private final Redis redis = new Redis();
    
    /**
     * In-memory (Caffeine) settings.
     */
    private final InMem inmem = new InMem();
    
    /**
     * Admin REST controller settings.
     */
    private final Admin admin = new Admin();
    
    @Data
    public static class Admin {
        /**
         * Enable the cache admin REST endpoints.
         * Default: false (controller is not registered).
         */
        private boolean enabled = false;
        
        /**
         * Base path for all admin endpoints.
         * Example: "/cache".
         */
        @SuppressWarnings("java:S1075") // giá trị mặc định của cache.admin.base-path, đã cấu hình được
        private String basePath = "/cache";
    }
    
    /**
     * Redis engine properties under "cache.redis.*".
     */
    @Data
    public static class Redis {
        /**
         * Enable Redis infrastructure (connection, template, helper) AND RedisCacheManager.
         * Set to {@code true} to activate Redis as a cache engine.
         */
        private boolean enabled = true;
        
        /**
         * Disable Spring Boot's default Redis auto-configurations.
         */
        private boolean disableAutoConfig = true;
        
        /**
         * Redis host name (default: localhost).
         */
        private String host = "localhost";
        
        /**
         * Redis port (default: 6379).
         */
        private int port = 6379;
        
        /**
         * Redis password (optional).
         */
        private String password;
        
        /**
         * Logical Redis database index (default: 0).
         */
        private int database = 0;
        
        /**
         * Enable SSL/TLS for Redis connection.
         */
        private boolean ssl = false;
        
        /**
         * Command timeout for Lettuce client interactions.
         * Default: PT5S (5 seconds).
         */
        private Duration commandTimeout = Duration.ofSeconds(5);
        
        /**
         * Default TTL for Redis caches when not specified by {@link #perCacheTtl}.
         * Default: PT30M (30 minutes).
         */
        private Duration defaultTtl = Duration.ofMinutes(30);
        
        /**
         * Per-cache TTL mapping (cacheName -> TTL). Applies only to Redis.
         * Example:
         * <pre>
         * cache:
         *   redis:
         *     per-cache-ttl:
         *       users: 15m
         *       products: 1h
         * </pre>
         */
        private Map<String, Duration> perCacheTtl = new HashMap<>();
        
        /**
         * Allow caching {@code null} values. Default: {@code false}.
         * Usually keep false; store a sentinel value instead if needed.
         */
        private boolean cacheNullValues = false;
        
        /**
         * Enable dynamic TTL on @Cacheable via cache name suffix, e.g. "users#15m".
         * When disabled, suffixes are ignored and default/per-cache TTLs apply.
         */
        private boolean cacheableDynamicTtlEnabled = true;
        
        /**
         * Use locking RedisCacheWriter if true, else non-locking.
         * Locking ensures consistency (mainly on CLEAR) but reduces throughput.
         * Default: false for better performance.
         */
        private boolean lockingCacheWriterEnabled = false;
        
        /**
         * Pub/Sub settings.
         */
        private final PubSub pubsub = new PubSub();
        
        /**
         * Redis Streams settings.
         */
        private final Stream stream = new Stream();
        
        @Data
        public static class Stream {
            /**
             * Enable Redis Streams infrastructure (executors, container, helpers).
             * When {@code true}, StreamMessageListenerContainer and related beans can be created.
             * Default: {@code false}.
             */
            private boolean enabled = false;
            
            /**
             * Number of threads used to deliver stream records to listeners (consumer callbacks).
             * Set near CPU cores for low latency.
             */
            private int listenerThreads = Math.max(2, Runtime.getRuntime().availableProcessors());
            
            /**
             * Queue capacity for the stream executor.
             */
            private int queueCapacity = 10_000;
            
            /**
             * Poll timeout for the stream container read loop.
             * Lower values reduce latency but increase CPU wakeups.
             * Default: PT1S.
             */
            private Duration pollTimeout = Duration.ofSeconds(1);
            
            /**
             * Max number of records to read per poll.
             * Trade-off between throughput and fairness across streams.
             * Default: 50.
             */
            private int batchSize = 50;
        }
        
        @Data
        public static class PubSub {
            /**
             * Enable RedisMessageListenerContainer for Pub/Sub.
             */
            private boolean enabled = true;
            
            /**
             * Number of threads used to deliver messages to listeners.
             * Keep this around CPU cores for low latency.
             */
            private int listenerThreads = Math.max(2, Runtime.getRuntime().availableProcessors());
            
            /**
             * Number of threads used for subscribe/unsubscribe operations.
             */
            private int subscriptionThreads = Math.max(2, Runtime.getRuntime().availableProcessors() / 2);
            
            /**
             * Queue capacity for both executors.
             */
            private int queueCapacity = 10_000;
            
            /**
             * In-memory invalidation listener properties under "cache.redis.pubsub.inmem-invalidation.*".
             */
            private final InMemInvalidation inmemInvalidation = new InMemInvalidation();
            
            /**
             * Properties for the in-memory invalidation listener.
             */
            @Data
            public static class InMemInvalidation {
                /**
                 * Enable registration/subscription of the in-memory invalidation listener bean.
                 * When {@code false}, the component will not be created even if Pub/Sub is enabled.
                 * Default: {@code true}.
                 */
                private boolean enabled = true;
                
                /**
                 * Redis channel name for in-memory cache invalidations.
                 * Default: {@link CacheConstants#CHANNEL_INMEM_INVALIDATE}.
                 */
                private String channel = CacheConstants.CHANNEL_INMEM_INVALIDATE;
            }
        }
    }
    
    /**
     * In-memory (Caffeine) engine properties under "cache.inmem.*".
     */
    @Data
    public static class InMem {
        /**
         * Enable the in-memory (Caffeine) CacheManager creation.
         * Set to {@code true} to activate Caffeine as a cache engine.
         */
        private boolean enabled = true;
        
        /**
         * Caffeine spec string. Example: {@code "maximumSize=20000,expireAfterWrite=10m"}.
         */
        private String spec;
        
        /**
         * Maximum number of entries per cache (when {@link #spec} is blank).
         * Default: 20,000.
         */
        private Long maximumSize = 20_000L;
        
        /**
         * Default expire-after-write duration per cache (when {@link #spec} is blank).
         * Typical: PT30M (30 minutes).
         */
        private Duration expireAfterWrite = Duration.ofMinutes(30);
        
        /**
         * Optional expire-after-access duration (when {@link #spec} is blank).
         * If null, not applied.
         */
        private Duration expireAfterAccess;
        
        /**
         * Use weak keys if {@code true}.
         */
        private boolean weakKeys = false;
        
        /**
         * Use weak values if {@code true}.
         */
        private boolean weakValues = false;
        
        /**
         * Record Caffeine statistics if {@code true}.
         */
        private boolean recordStats = false;
        
        /**
         * Allow caching {@code null} values. Default: {@code false}.
         * Note: consider leaving this false to avoid ambiguity.
         */
        private boolean cacheNullValues = false;
        
        /**
         * Enable dynamic TTL on @Cacheable by suffixing the cache name, e.g. "users#15m".
         * When disabled, suffixes are ignored and default/per-spec TTLs apply.
         */
        private boolean cacheableDynamicTtlEnabled = true;
    }
    
    /**
     * Primary engine selector.
     */
    public enum Primary {
        IN_MEM, REDIS
    }
}
