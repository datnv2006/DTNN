package com.fis.cache.helper;

import org.springframework.cache.CacheManager;

/**
 * @author Phuc Vu Minh
 * @since 26/08/2025
 */
public final class InMemCacheHelper extends CacheHelper {
    
    public InMemCacheHelper(CacheManager cacheManager) {
        super(cacheManager);
    }
}
