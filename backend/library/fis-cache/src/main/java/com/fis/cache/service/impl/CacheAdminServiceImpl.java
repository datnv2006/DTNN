package com.fis.cache.service.impl;

import com.fis.cache.config.properties.CacheProperties;
import com.fis.cache.constants.CacheBeanNames;
import com.fis.cache.constants.CacheConstants;
import com.fis.cache.constants.CacheManagerNames;
import com.fis.cache.helper.CacheHelper;
import com.fis.cache.helper.InMemCacheHelper;
import com.fis.cache.helper.RedisCacheHelper;
import com.fis.cache.helper.RedisHelper;
import com.fis.cache.model.InMemInvalidationMessage;
import com.fis.cache.service.CacheAdminService;
import com.fis.core.context.NodeIdHolder;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.*;

import static com.fis.cache.constants.CacheConstants.IN_MEM;
import static com.fis.cache.constants.CacheConstants.REDIS;

/**
 * @author Phuc Vu Minh
 * @since 28/08/2025
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CacheAdminServiceImpl implements CacheAdminService {
    
    private static final String PRIMARY = "primary";
    
    private final CacheManager primaryCacheManager;
    private final CacheProperties cacheProperties;
    
    @Nullable
    @Qualifier(CacheManagerNames.IN_MEM)
    private final CacheManager inMemCacheManager;
    
    @Nullable
    @Qualifier(CacheManagerNames.REDIS)
    private final CacheManager redisCacheManager;
    
    @Nullable
    @Qualifier(CacheBeanNames.IN_MEM_CACHE_HELPER)
    private final InMemCacheHelper inMemCacheHelper;
    
    @Nullable
    @Qualifier(CacheBeanNames.REDIS_CACHE_HELPER)
    private final RedisCacheHelper redisCacheHelper;
    
    @Nullable
    private final RedisHelper redisHelper;
    
    @Override
    public Map<String, Object> engines() {
        Map<String, Object> m = new LinkedHashMap<>();
        List<String> available = new ArrayList<>();
        
        if (inMemCacheManager != null) {
            available.add(IN_MEM);
        }
        if (redisCacheManager != null) {
            available.add(REDIS);
        }
        
        String primary = detectPrimaryForDisplay();
        
        m.put(PRIMARY, primary);
        m.put("available", available);
        
        return m;
    }
    
    @Override
    public Set<String> listCaches(@Nullable String engine) {
        return pickHelper(engine).cacheNames();
    }
    
    @Override
    public <T> Optional<T> get(String cacheName, String key, Class<T> type, @Nullable String engine) {
        return pickHelper(engine).get(cacheName, key, type);
    }
    
    @Override
    public void put(String cacheName, String key, Object value, @Nullable String engine) {
        pickHelper(engine).put(cacheName, key, value);
    }
    
    @Override
    public boolean evictIfPresent(String cacheName, String key, @Nullable String engine) {
        boolean removed = pickHelper(engine).evictIfPresent(cacheName, key);
        if (isInMemEngine(engine)) {
            publishInvalidate(InMemInvalidationMessage.Action.EVICT_KEY, cacheName, key);
        }
        return removed;
    }
    
    @Override
    public void clear(String cacheName, @Nullable String engine) {
        pickHelper(engine).clear(cacheName);
        if (isInMemEngine(engine)) {
            publishInvalidate(InMemInvalidationMessage.Action.CLEAR_CACHE, cacheName, null);
        }
    }
    
    @Override
    public void clearAllCaches(@Nullable String engine) {
        if (isRedisEngine(engine)) {
            if (redisHelper != null) {
                boolean ok = redisHelper.flushDb(true);
                log.info("FLUSHDB issued for Redis cache engine. Result={}", ok);
            } else {
                log.warn("RedisHelper not available; falling back to CacheManager.clearAllCaches()");
                pickHelper(engine).clearAllCaches();
            }
            return;
        }
        
        pickHelper(engine).clearAllCaches();
        if (isInMemEngine(engine)) {
            publishInvalidate(InMemInvalidationMessage.Action.CLEAR_ALL, null, null);
        }
    }
    
    @Override
    public Map<String, Object> stats(String cacheName, @Nullable String engine) {
        CacheHelper h = pickHelper(engine);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("engine", engineOrPrimary(engine));
        
        boolean present = h.hasCache(cacheName);
        out.put("cachePresent", present);
        if (!present) {
            return out;
        }
        
        try {
            Cache springCache = h.getCache(cacheName);
            if (springCache == null) {
                return out;
            }
            
            Object nativeCache = springCache.getNativeCache();
            
            // Only attach "caffeine" section when underlying cache is Caffeine
            extractCaffeineStats(nativeCache).ifPresent(stats -> out.put("caffeine", stats));
        } catch (Exception ex) {
            log.warn("Failed to get cache stats for cache='{}', engine='{}'", cacheName, out.get("engine"), ex);
        }
        
        return out;
    }
    
    // region Internals
    
    private boolean isInMemEngine(@Nullable String engine) {
        String e = engineOrPrimary(engine);
        return CacheConstants.IN_MEM.equals(e) || primaryCacheManager == inMemCacheManager;
    }
    
    private boolean isRedisEngine(@Nullable String engine) {
        String e = engineOrPrimary(engine);
        return CacheConstants.REDIS.equals(e) || primaryCacheManager == redisCacheManager;
    }
    
    private void publishInvalidate(InMemInvalidationMessage.Action action,
                                   @Nullable String cacheName,
                                   @Nullable Object key) {
        if (redisHelper == null) {
            log.debug("Skip publishing in-mem invalidation (RedisHelper unavailable). action={}, cache={}, key={}",
                    action, cacheName, key);
            return;
        }
        InMemInvalidationMessage msg = InMemInvalidationMessage.builder()
                .action(action)
                .cacheName(cacheName)
                .key(key)
                .origin(NodeIdHolder.id())
                .build();
        try {
            redisHelper.publish(resolveChannel(), msg);
        } catch (Exception ex) {
            log.warn("Failed to publish in-mem invalidation. action={}, cache={}, key={}, err={}",
                    action, cacheName, key, ex.getMessage());
        }
    }
    
    private String resolveChannel() {
        String channel = cacheProperties
                .getRedis()
                .getPubsub()
                .getInmemInvalidation()
                .getChannel();
        if (StringUtils.hasText(channel)) {
            return channel;
        }
        return CacheConstants.CHANNEL_INMEM_INVALIDATE;
    }
    
    private Optional<Map<String, Object>> extractCaffeineStats(Object nativeCache) {
        if (nativeCache instanceof com.github.benmanes.caffeine.cache.Cache<?, ?> c) {
            Map<String, Object> caffeine = new LinkedHashMap<>();
            CacheStats st = c.stats();
            
            // Basic counters; note: require Caffeine cache built with recordStats()
            caffeine.put("estimatedSize", c.estimatedSize());
            caffeine.put("hitCount", st.hitCount());
            caffeine.put("missCount", st.missCount());
            caffeine.put("requestCount", st.requestCount());
            caffeine.put("hitRate", st.hitRate());
            
            return Optional.of(caffeine);
        }
        return Optional.empty();
    }
    
    private CacheHelper pickHelper(@Nullable String engine) {
        String e = engineOrPrimary(engine);
        
        if (CacheConstants.IN_MEM.equals(e)) {
            if (inMemCacheHelper != null) {
                return inMemCacheHelper;
            }
            if (inMemCacheManager != null) {
                return new CacheHelper(inMemCacheManager);
            }
            throw notAvailable(CacheConstants.IN_MEM);
        }
        
        if (CacheConstants.REDIS.equals(e)) {
            if (redisCacheHelper != null) {
                return redisCacheHelper;
            }
            if (redisCacheManager != null) {
                return new CacheHelper(redisCacheManager);
            }
            throw notAvailable(CacheConstants.REDIS);
        }
        
        return new CacheHelper(primaryCacheManager);
    }
    
    private String engineOrPrimary(@Nullable String engine) {
        if (StringUtils.hasText(engine)) {
            return engine.trim().toLowerCase(Locale.ROOT);
        }
        if (primaryCacheManager == inMemCacheManager) {
            return CacheConstants.IN_MEM;
        }
        if (primaryCacheManager == redisCacheManager) {
            return CacheConstants.REDIS;
        }
        return PRIMARY;
    }
    
    private IllegalArgumentException notAvailable(String engine) {
        return new IllegalArgumentException("Engine not available: " + engine);
    }
    
    private String detectPrimaryForDisplay() {
        if (primaryCacheManager == inMemCacheManager) {
            return CacheConstants.IN_MEM;
        }
        if (primaryCacheManager == redisCacheManager) {
            return CacheConstants.REDIS;
        }
        return "other";
    }
    
    // endregion
}
