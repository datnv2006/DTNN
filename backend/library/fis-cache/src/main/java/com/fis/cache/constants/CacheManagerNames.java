package com.fis.cache.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 25/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CacheManagerNames {
    
    /**
     * Redis cache manager bean name
     */
    public static final String REDIS = "redisCacheManager";
    
    /**
     * In-memory (Caffeine) cache manager bean name
     */
    public static final String IN_MEM = "inMemCacheManager";
}
