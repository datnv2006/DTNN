package com.fis.cache.service;

import org.springframework.lang.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * @author Phuc Vu Minh
 * @since 28/08/2025
 */
public interface CacheAdminService {
    
    /**
     * List available engines and which one is primary.
     *
     * @return map with keys: "primary", "available"
     */
    Map<String, Object> engines();
    
    /**
     * Get all cache names for a given (or primary) engine.
     *
     * @param engine target engine or null for primary
     * @return set of cache names
     */
    Set<String> listCaches(@Nullable String engine);
    
    /**
     * Get a cached value, typed, if present.
     *
     * @param cacheName cache name
     * @param key       entry key as string
     * @param type      expected type
     * @param engine    target engine or null for primary
     * @param <T>       generic type
     * @return Optional value if present and type matches
     */
    <T> Optional<T> get(String cacheName, String key, Class<T> type, @Nullable String engine);
    
    /**
     * Put (upsert) a value into cache.
     */
    void put(String cacheName, String key, Object value, @Nullable String engine);
    
    /**
     * Evict a key if present.
     *
     * @return true if a mapping was removed
     */
    boolean evictIfPresent(String cacheName, String key, @Nullable String engine);
    
    /**
     * Clear a single cache by name.
     */
    void clear(String cacheName, @Nullable String engine);
    
    /**
     * Clear all caches for the given (or primary) engine.
     */
    void clearAllCaches(@Nullable String engine);
    
    /**
     * Return basic stats for a cache. For Caffeine: size & hit/miss if recordStats=true.
     *
     * @return structured map (engine, cachePresent, caffeine stats if applicable)
     */
    Map<String, Object> stats(String cacheName, @Nullable String engine);
}
