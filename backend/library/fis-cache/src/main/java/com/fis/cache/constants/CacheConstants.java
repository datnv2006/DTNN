package com.fis.cache.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 25/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CacheConstants {
    
    public static final String IN_MEM = "inmem";
    public static final String REDIS = "redis";
    
    /**
     * Redis Pub/Sub channel used to propagate in-memory cache invalidations.
     */
    public static final String CHANNEL_INMEM_INVALIDATE = "cache::invalidate::inmem";
}
