package com.fis.cache.listener;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.cache.config.properties.CacheProperties;
import com.fis.cache.constants.CacheConstants;
import com.fis.cache.helper.InMemCacheHelper;
import com.fis.cache.helper.RedisPubSubHelper;
import com.fis.cache.model.InMemInvalidationMessage;
import com.fis.cache.util.RedisPubSubUtils;
import com.fis.core.context.NodeIdHolder;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Subscribes to Redis Pub/Sub channel and applies in-memory cache invalidations
 * on this node using {@link InMemCacheHelper}.
 *
 * <p>Active only when:
 * <ul>
 *   <li>Redis Pub/Sub is enabled: {@code cache.redis.pubsub.enabled=true}</li>
 *   <li>In-memory cache helper bean is present</li>
 * </ul>
 *
 * @author Phuc Vu Minh
 * @since 02/10/2025
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnBean({RedisPubSubHelper.class, InMemCacheHelper.class})
@ConditionalOnProperty(prefix = "cache.redis.pubsub", name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty(
        prefix = "cache.redis.pubsub.inmem-invalidation",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class InMemInvalidationListener {
    
    private final RedisTemplate<String, Object> redisTemplate;
    private final RedisPubSubHelper pubSubHelper;
    private final InMemCacheHelper inMemCacheHelper;
    private final ObjectMapper objectMapper;
    private final CacheProperties cacheProperties;
    
    /**
     * Subscribe once at startup.
     */
    @PostConstruct
    public void subscribe() {
        String channel = resolveChannel();
        pubSubHelper.subscribe(listener(), channel);
        log.info("Subscribed in-mem invalidation listener to channel '{}'", channel);
    }
    
    // region Internals
    
    /**
     * MessageListener that parses JSON payload and applies the invalidation.
     */
    private MessageListener listener() {
        return (Message message, byte[] pattern) -> {
            try {
                InMemInvalidationMessage m = RedisPubSubUtils.convert(
                        redisTemplate, objectMapper, message, InMemInvalidationMessage.class);
                handle(m);
            } catch (Exception ex) {
                log.warn("Failed to process in-mem invalidation message: {}", ex.getMessage());
            }
        };
    }
    
    /**
     * Apply invalidation to local Caffeine via InMemCacheHelper.
     */
    private void handle(InMemInvalidationMessage m) {
        if (m == null || m.getAction() == null || NodeIdHolder.id().equals(m.getOrigin())) {
            return;
        }
        switch (m.getAction()) {
            case EVICT_KEY -> evictKey(m);
            case CLEAR_CACHE -> clearCache(m);
            case CLEAR_ALL -> {
                inMemCacheHelper.clearAllCaches();
                log.debug("Cleared ALL caches on this node");
            }
        }
    }
    
    private void evictKey(InMemInvalidationMessage m) {
        if (m.getCacheName() != null && m.getKey() != null) {
            inMemCacheHelper.evict(m.getCacheName(), m.getKey());
            log.debug("Evicted key from cache (name={}, key={})", m.getCacheName(), m.getKey());
        }
    }

    private void clearCache(InMemInvalidationMessage m) {
        if (m.getCacheName() != null) {
            inMemCacheHelper.clear(m.getCacheName());
            log.debug("Cleared cache (name={})", m.getCacheName());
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
    
    // endregion
}
