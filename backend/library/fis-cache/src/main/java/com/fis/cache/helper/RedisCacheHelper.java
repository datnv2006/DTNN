package com.fis.cache.helper;

import org.springframework.cache.CacheManager;

/**
 * @author Phuc Vu Minh
 * @since 26/08/2025
 */
public final class RedisCacheHelper extends CacheHelper {
    
    public RedisCacheHelper(CacheManager cacheManager) {
        super(cacheManager);
    }
}
