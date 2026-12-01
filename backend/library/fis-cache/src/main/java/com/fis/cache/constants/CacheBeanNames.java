package com.fis.cache.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 19/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CacheBeanNames {
    
    public static final String REDIS_TASK_EXECUTOR = "redisTaskExecutor";
    public static final String REDIS_SUBSCRIPTION_EXECUTOR = "redisSubscriptionExecutor";
    public static final String REDIS_STREAM_EXECUTOR = "redisStreamExecutor";
    public static final String REDIS_CACHE_HELPER = "redisCacheHelper";
    public static final String IN_MEM_CACHE_HELPER = "inMemCacheHelper";
}
