package com.fis.cache.manager;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.lang.NonNull;

import java.time.Duration;
import java.util.Map;

/**
 * RedisCacheManager that allows dynamic TTL per @Cacheable call by encoding
 * TTL as a suffix in cache name, e.g. "users#15m" or "users#PT15M".
 * Usage:
 * <pre>
 *  &#64;Cacheable(cacheNames = "users#15m", key = "#id")
 *  public UserDto findById(String id) { ... }
 *  </pre>
 * <p>
 * When disabled via feature flag, behavior falls back to default TTLs.
 * Notes:
 * - Each distinct suffix becomes a distinct cache name (e.g. "users#15m").
 * - TTL string is parsed via Spring Boot's DurationStyle (e.g., "15m", "2h", "PT30M").
 *
 * @author Phuc Vu Minh
 * @since 26/08/2025
 */
@Slf4j
public class CustomRedisCacheManager extends RedisCacheManager {
    
    private final boolean dynamicTtlEnabled;
    
    /**
     * @param writer                    chosen RedisCacheWriter (locking or non-locking)
     * @param defaultConfig             base RedisCacheConfiguration
     * @param allowRuntimeCacheCreation whether to allow creating caches at runtime
     * @param initialConfigs            pre-seeded cache configurations
     * @param dynamicTtlEnabled         feature flag for enabling "#ttl" suffix parsing
     */
    public CustomRedisCacheManager(RedisCacheWriter writer,
                                   RedisCacheConfiguration defaultConfig,
                                   boolean allowRuntimeCacheCreation,
                                   Map<String, RedisCacheConfiguration> initialConfigs,
                                   boolean dynamicTtlEnabled) {
        super(writer, defaultConfig, allowRuntimeCacheCreation, initialConfigs);
        this.dynamicTtlEnabled = dynamicTtlEnabled;
    }
    
    public CustomRedisCacheManager(RedisCacheWriter writer,
                                   RedisCacheConfiguration defaultConfig,
                                   Map<String, RedisCacheConfiguration> initialConfigs,
                                   boolean dynamicTtlEnabled) {
        this(writer, defaultConfig, true, initialConfigs, dynamicTtlEnabled);
    }
    
    @NonNull
    @Override
    protected RedisCache createRedisCache(@NonNull String name, RedisCacheConfiguration cacheConfig) {
        if (!dynamicTtlEnabled) {
            return super.createRedisCache(name, cacheConfig);
        }
        
        // Pattern: "<cacheName>#<ttl>", e.g. "users#15m"
        int sep = name.indexOf('#');
        if (sep > 0 && sep < name.length() - 1) {
            String ttlText = name.substring(sep + 1);
            try {
                Duration parsed = DurationStyle.detectAndParse(ttlText);
                Duration ttl = sanitizeTtl(parsed);
                cacheConfig = cacheConfig.entryTtl(ttl);
            } catch (Exception ex) {
                log.warn("Invalid TTL suffix '{}' for cache '{}'; using default/per-cache TTL. Error: {}",
                        ttlText, name, ex.getMessage());
            }
        }
        
        return super.createRedisCache(name, cacheConfig);
    }
    
    private static Duration sanitizeTtl(Duration ttl) {
        return (ttl == null || ttl.isNegative()) ? Duration.ZERO : ttl;
    }
}
