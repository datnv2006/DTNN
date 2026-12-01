package com.fis.cache.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Message used to invalidate Caffeine caches across nodes via Redis Pub/Sub.
 *
 * <p>Supported actions:
 * <ul>
 *   <li>EVICT_KEY  : remove one entry by cacheName + key</li>
 *   <li>CLEAR_CACHE: clear one cache by name</li>
 *   <li>CLEAR_ALL  : clear all caches on the node</li>
 * </ul>
 *
 * @author Phuc Vu Minh
 * @since 02/10/2025
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InMemInvalidationMessage {
    
    /**
     * Optional logical origin marker (not required by listener).
     */
    private String origin;
    
    /**
     * Target cache name (nullable for CLEAR_ALL).
     */
    private String cacheName;
    
    /**
     * Target cache key (only for EVICT_KEY).
     */
    private Object key;
    
    /**
     * What to do.
     */
    private Action action;
    
    public enum Action {
        EVICT_KEY, CLEAR_CACHE, CLEAR_ALL
    }
}
