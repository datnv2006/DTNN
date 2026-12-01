package com.fis.cache.helper;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;

import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * @author Phuc Vu Minh
 * @since 26/08/2025
 */
@RequiredArgsConstructor
public class CacheHelper {
    
    protected final CacheManager cacheManager;
    
    // region Core Resolution
    
    /**
     * Retrieve a cache or throw if not found.
     */
    public Cache getCache(String cacheName) {
        Cache cache = cacheManager.getCache(cacheName);
        if (cache == null) {
            throw new IllegalArgumentException("Cache not found: " + cacheName);
        }
        return cache;
    }
    
    /**
     * @return true if a cache with the given name exists in this CacheManager.
     */
    public boolean hasCache(@NonNull String cacheName) {
        for (String n : cacheManager.getCacheNames()) {
            if (Objects.equals(n, cacheName)) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * Expose cache names from the underlying CacheManager.
     */
    public Set<String> cacheNames() {
        return new LinkedHashSet<>(cacheManager.getCacheNames());
    }
    
    // endregion
    
    // region Basic Get / Put
    
    /**
     * Put a value into cache (overwrites existing).
     */
    public void put(@NonNull String cacheName, @NonNull Object key, @Nullable Object value) {
        getCache(cacheName).put(key, value);
    }
    
    /**
     * Put only if absent.
     *
     * @return true if inserted, false if key already existed.
     */
    public boolean putIfAbsent(@NonNull String cacheName, @NonNull Object key, @Nullable Object value) {
        Cache.ValueWrapper existing = getCache(cacheName).putIfAbsent(key, value);
        return existing == null;
    }
    
    /**
     * Get with target type, wrapped as Optional (empty if missing or wrong type).
     */
    public <T> Optional<T> get(@NonNull String cacheName, @NonNull Object key, @NonNull Class<T> type) {
        Cache.ValueWrapper vw = getCache(cacheName).get(key);
        return safeCast(vw, type);
    }
    
    /**
     * Get with default value if absent or wrong type.
     */
    public <T> T getOrDefault(@NonNull String cacheName, @NonNull Object key, @NonNull Class<T> type, @Nullable T defaultValue) {
        return get(cacheName, key, type).orElse(defaultValue);
    }
    
    /**
     * Check presence of a key (works even if null values are allowed).
     */
    public boolean contains(@NonNull String cacheName, @NonNull Object key) {
        return getCache(cacheName).get(key) != null;
    }
    
    /**
     * Alias for contains.
     */
    public boolean isPresent(@NonNull String cacheName, @NonNull Object key) {
        return contains(cacheName, key);
    }
    
    // endregion
    
    // region Load / Compute
    
    /**
     * Atomically get or load via Callable and cache the loaded value.
     */
    public <T> T getOrLoad(@NonNull String cacheName, @NonNull Object key, @NonNull Callable<T> loader) {
        return getCache(cacheName).get(key, loader);
    }
    
    /**
     * Compute-if-absent via Supplier.
     */
    public <T> T computeIfAbsent(@NonNull String cacheName, @NonNull Object key, @NonNull Supplier<? extends T> supplier) {
        return getCache(cacheName).get(key, supplier::get);
    }
    
    /**
     * Update an entry by applying a mapper. If absent, no-op unless you decide to seed default.
     * NOTE: This is a simple read-modify-put and is not atomic across threads.
     */
    public <T> Optional<T> update(@NonNull String cacheName,
                                  @NonNull Object key,
                                  @NonNull Class<T> type,
                                  @NonNull UnaryOperator<T> mapper) {
        Optional<T> cur = get(cacheName, key, type);
        if (cur.isEmpty()) {
            return Optional.empty();
        }
        
        T next = mapper.apply(cur.get());
        put(cacheName, key, next);
        
        return Optional.ofNullable(next);
    }
    
    // endregion
    
    // region Bulk Ops
    
    /**
     * Put many entries (overwrites existing).
     */
    public void putAll(@NonNull String cacheName, @NonNull Map<?, ?> entries) {
        if (entries.isEmpty()) {
            return;
        }
        
        Cache cache = getCache(cacheName);
        entries.forEach(cache::put);
    }
    
    /**
     * Evict many keys (best-effort, short-circuit on empty).
     */
    public void evictAll(@NonNull String cacheName, @NonNull Iterable<?> keys) {
        Cache cache = getCache(cacheName);
        for (Object k : keys) {
            cache.evict(k);
        }
    }
    
    /**
     * Get all present values for provided keys (skips missing/wrong-type).
     */
    public <T> Map<Object, T> getAllPresent(@NonNull String cacheName, @NonNull Collection<?> keys, @NonNull Class<T> type) {
        Map<Object, T> result = new LinkedHashMap<>();
        
        Cache cache = getCache(cacheName);
        for (Object k : keys) {
            Cache.ValueWrapper vw = cache.get(k);
            if (vw == null) {
                continue;
            }
            
            Object v = vw.get();
            if (type.isInstance(v)) {
                result.put(k, type.cast(v));
            }
        }
        
        return result;
    }
    
    // endregion
    
    // region Eviction / Clear
    
    /**
     * Evict a key (no-op if not present).
     */
    public void evict(@NonNull String cacheName, @NonNull Object key) {
        getCache(cacheName).evict(key);
    }
    
    /**
     * Evict a key if present. @return true if a mapping was removed.
     */
    public boolean evictIfPresent(@NonNull String cacheName, @NonNull Object key) {
        return getCache(cacheName).evictIfPresent(key);
    }
    
    /**
     * Clear a single cache.
     */
    public void clear(@NonNull String cacheName) {
        getCache(cacheName).clear();
    }
    
    /**
     * Clear all caches managed by this CacheManager.
     */
    public void clearAllCaches() {
        for (String name : cacheManager.getCacheNames()) {
            Cache c = cacheManager.getCache(name);
            if (c != null) {
                c.clear();
            }
        }
    }
    
    // endregion
    
    // region Introspection
    
    /**
     * Unwrap native cache implementation for advanced operations (e.g., Caffeine stats).
     * Prefer to guard call sites with instanceof checks.
     */
    @SuppressWarnings("unchecked")
    public <N> Optional<N> unwrapNative(@NonNull String cacheName, @NonNull Class<N> nativeType) {
        Object nativeCache = getCache(cacheName).getNativeCache();
        return nativeType.isInstance(nativeCache) ? Optional.of((N) nativeCache) : Optional.empty();
    }
    
    // endregion
    
    // region Helpers
    
    private <T> Optional<T> safeCast(Cache.ValueWrapper value, Class<T> type) {
        if (value == null) {
            return Optional.empty();
        }
        Object v = value.get();
        return type.isInstance(v) ? Optional.of(type.cast(v)) : Optional.empty();
    }
    
    // endregion
}
