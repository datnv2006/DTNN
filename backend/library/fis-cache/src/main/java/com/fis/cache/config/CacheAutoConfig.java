package com.fis.cache.config;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.impl.LaissezFaireSubTypeValidator;
import com.fis.cache.config.properties.CacheProperties;
import com.fis.cache.constants.CacheBeanNames;
import com.fis.cache.constants.CacheManagerNames;
import com.fis.cache.helper.*;
import com.fis.cache.manager.CustomCaffeineCacheManager;
import com.fis.cache.manager.CustomRedisCacheManager;
import com.fis.common.util.MapperUtils;
import com.fis.core.util.CoreUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.cache.CacheKeyPrefix;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;
import org.springframework.lang.Nullable;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 23/08/2025
 */
@Slf4j
@EnableCaching
@AutoConfiguration
@RequiredArgsConstructor
public class CacheAutoConfig {
    
    private final CacheProperties cacheProperties;
    
    // region Redis Infrastructure
    
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "cache.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
    public LettuceConnectionFactory redisConnectionFactory() {
        CacheProperties.Redis r = cacheProperties.getRedis();
        
        RedisStandaloneConfiguration standalone = new RedisStandaloneConfiguration(r.getHost(), r.getPort());
        standalone.setDatabase(r.getDatabase());
        if (r.getPassword() != null && !r.getPassword().isBlank()) {
            standalone.setPassword(RedisPassword.of(r.getPassword()));
        }
        
        LettuceClientConfiguration.LettuceClientConfigurationBuilder client =
                LettuceClientConfiguration.builder().commandTimeout(r.getCommandTimeout());
        if (r.isSsl()) {
            client.useSsl();
        }
        
        log.debug("Redis LettuceConnectionFactory configured (host={}, port={}, db={})",
                r.getHost(), r.getPort(), r.getDatabase());
        
        return new LettuceConnectionFactory(standalone, client.build());
    }
    
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "cache.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
    public GenericJackson2JsonRedisSerializer redisJsonSerializer() {
        ObjectMapper om = MapperUtils.createObjectMapper(true, true, null, null);
        om.activateDefaultTyping(LaissezFaireSubTypeValidator.instance, ObjectMapper.DefaultTyping.NON_FINAL, JsonTypeInfo.As.PROPERTY);
        return new GenericJackson2JsonRedisSerializer(om);
    }
    
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "cache.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
    public RedisTemplate<String, Object> redisTemplate(LettuceConnectionFactory cf,
                                                       GenericJackson2JsonRedisSerializer redisJsonSerializer) {
        RedisTemplate<String, Object> tpl = new RedisTemplate<>();
        StringRedisSerializer str = new StringRedisSerializer();
        tpl.setConnectionFactory(cf);
        tpl.setKeySerializer(str);
        tpl.setHashKeySerializer(str);
        tpl.setValueSerializer(redisJsonSerializer);
        tpl.setHashValueSerializer(redisJsonSerializer);
        tpl.afterPropertiesSet();
        return tpl;
    }
    
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "cache.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
    public RedisHelper redisHelper(RedisTemplate<String, Object> redisTemplate) {
        return new RedisHelper(redisTemplate);
    }
    
    @Bean(CacheBeanNames.REDIS_TASK_EXECUTOR)
    @ConditionalOnBean(LettuceConnectionFactory.class)
    @ConditionalOnMissingBean(name = CacheBeanNames.REDIS_TASK_EXECUTOR)
    @ConditionalOnProperty(prefix = "cache.redis.pubsub", name = "enabled", havingValue = "true", matchIfMissing = true)
    public ThreadPoolTaskExecutor redisTaskExecutor() {
        CacheProperties.Redis.PubSub ps = cacheProperties.getRedis().getPubsub();
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setThreadNamePrefix("redis-msg-");
        ex.setCorePoolSize(ps.getListenerThreads());
        ex.setMaxPoolSize(ps.getListenerThreads());
        ex.setQueueCapacity(ps.getQueueCapacity());
        ex.initialize();
        return ex;
    }
    
    @Bean(CacheBeanNames.REDIS_SUBSCRIPTION_EXECUTOR)
    @ConditionalOnBean(LettuceConnectionFactory.class)
    @ConditionalOnMissingBean(name = CacheBeanNames.REDIS_SUBSCRIPTION_EXECUTOR)
    @ConditionalOnProperty(prefix = "cache.redis.pubsub", name = "enabled", havingValue = "true", matchIfMissing = true)
    public ThreadPoolTaskExecutor redisSubscriptionExecutor() {
        CacheProperties.Redis.PubSub ps = cacheProperties.getRedis().getPubsub();
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setThreadNamePrefix("redis-sub-");
        ex.setCorePoolSize(ps.getSubscriptionThreads());
        ex.setMaxPoolSize(ps.getSubscriptionThreads());
        ex.setQueueCapacity(ps.getQueueCapacity());
        ex.initialize();
        return ex;
    }
    
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(LettuceConnectionFactory.class)
    @ConditionalOnProperty(prefix = "cache.redis.pubsub", name = "enabled", havingValue = "true", matchIfMissing = true)
    public RedisMessageListenerContainer redisMessageListenerContainer(LettuceConnectionFactory cf,
                                                                       @Qualifier(CacheBeanNames.REDIS_TASK_EXECUTOR) ThreadPoolTaskExecutor redisTaskExecutor,
                                                                       @Qualifier(CacheBeanNames.REDIS_SUBSCRIPTION_EXECUTOR) ThreadPoolTaskExecutor redisSubscriptionExecutor) {
        CacheProperties.Redis.PubSub ps = cacheProperties.getRedis().getPubsub();
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(cf);
        container.setTaskExecutor(redisTaskExecutor); // Deliver messages
        container.setSubscriptionExecutor(redisSubscriptionExecutor); // Subscribe/unsubscribe ops
        
        log.debug("RedisMessageListenerContainer configured (listenerThreads={}, subscriptionThreads={})",
                ps.getListenerThreads(), ps.getSubscriptionThreads());
        return container;
    }
    
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(RedisMessageListenerContainer.class)
    @ConditionalOnProperty(prefix = "cache.redis.pubsub", name = "enabled", havingValue = "true", matchIfMissing = true)
    public RedisPubSubHelper redisPubSubHelper(RedisMessageListenerContainer container) {
        return new RedisPubSubHelper(container);
    }
    
    @Bean(CacheBeanNames.REDIS_STREAM_EXECUTOR)
    @ConditionalOnBean(LettuceConnectionFactory.class)
    @ConditionalOnMissingBean(name = CacheBeanNames.REDIS_STREAM_EXECUTOR)
    @ConditionalOnProperty(prefix = "cache.redis.stream", name = "enabled", havingValue = "true")
    public ThreadPoolTaskExecutor redisStreamExecutor() {
        CacheProperties.Redis.Stream s = cacheProperties.getRedis().getStream();
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setThreadNamePrefix("redis-stream-");
        ex.setCorePoolSize(s.getListenerThreads());
        ex.setMaxPoolSize(s.getListenerThreads());
        ex.setQueueCapacity(s.getQueueCapacity());
        ex.initialize();
        return ex;
    }
    
    @Bean
    @ConditionalOnBean(LettuceConnectionFactory.class)
    @ConditionalOnProperty(prefix = "cache.redis.stream", name = "enabled", havingValue = "true")
    public StreamMessageListenerContainer<String, MapRecord<String, String, String>> redisStreamContainer(
            LettuceConnectionFactory cf,
            @Qualifier(CacheBeanNames.REDIS_STREAM_EXECUTOR) ThreadPoolTaskExecutor executor) {
        CacheProperties.Redis.Stream s = cacheProperties.getRedis().getStream();
        StreamMessageListenerContainer.StreamMessageListenerContainerOptions<String, MapRecord<String, String, String>> opts =
                StreamMessageListenerContainer.StreamMessageListenerContainerOptions
                        .builder()
                        .pollTimeout(s.getPollTimeout())
                        .batchSize(s.getBatchSize())
                        .executor(executor)
                        .build();
        
        StreamMessageListenerContainer<String, MapRecord<String, String, String>> container =
                StreamMessageListenerContainer.create(cf, opts);
        container.start();
        return container;
    }
    
    @Bean
    @ConditionalOnMissingBean(RedisStreamHelper.class)
    @ConditionalOnBean({RedisTemplate.class, StreamMessageListenerContainer.class})
    @ConditionalOnProperty(prefix = "cache.redis.stream", name = "enabled", havingValue = "true")
    public RedisStreamHelper redisStreamHelper(
            RedisTemplate<String, Object> redisTemplate,
            StreamMessageListenerContainer<String, MapRecord<String, String, String>> container,
            ObjectProvider<ObjectMapper> omProvider) {
        ObjectMapper om = omProvider.getIfAvailable(
                () -> MapperUtils.createObjectMapper(true, true, null, null)
        );
        return new RedisStreamHelper(redisTemplate, container, om);
    }
    
    // endregion
    
    // region Redis CacheManager
    
    @Bean(name = CacheManagerNames.REDIS)
    @ConditionalOnMissingBean(name = CacheManagerNames.REDIS)
    @ConditionalOnProperty(prefix = "cache.redis", name = "enabled", havingValue = "true", matchIfMissing = true)
    public CacheManager redisCacheManager(LettuceConnectionFactory cf,
                                          GenericJackson2JsonRedisSerializer redisJsonSerializer) {
        RedisCacheConfiguration base = baseRedisConfig(redisJsonSerializer);
        
        // Build per-cache configuration from perCacheTtl
        Map<String, RedisCacheConfiguration> perCache = new HashMap<>();
        cacheProperties.getRedis().getPerCacheTtl().forEach((name, ttl) ->
                perCache.put(name, base.entryTtl(safeTtl(ttl))));
        
        // Seed initial cache names (without custom TTL) -> use base config if absent
        if (cacheProperties.getCacheNames() != null && !cacheProperties.getCacheNames().isEmpty()) {
            for (String name : cacheProperties.getCacheNames()) {
                perCache.putIfAbsent(name, base);
            }
        }
        
        // Choose writer (locking or non-locking) once at startup
        boolean useLocking = cacheProperties.getRedis().isLockingCacheWriterEnabled();
        RedisCacheWriter writer = useLocking
                ? RedisCacheWriter.lockingRedisCacheWriter(cf)
                : RedisCacheWriter.nonLockingRedisCacheWriter(cf);
        
        if (cacheProperties.getRedis().isCacheableDynamicTtlEnabled()) {
            return new CustomRedisCacheManager(writer, base, true, perCache, true);
        }
        
        // No dynamic TTL -> standard builder path
        RedisCacheManager.RedisCacheManagerBuilder builder =
                RedisCacheManager.builder(writer)
                        .cacheDefaults(base)
                        .withInitialCacheConfigurations(perCache);
        
        return builder.build();
    }
    
    @Bean(name = CacheBeanNames.REDIS_CACHE_HELPER)
    @ConditionalOnMissingBean(name = CacheBeanNames.REDIS_CACHE_HELPER)
    @ConditionalOnBean(name = CacheManagerNames.REDIS)
    public RedisCacheHelper redisCacheHelper(@Qualifier(CacheManagerNames.REDIS) CacheManager cacheManager) {
        return new RedisCacheHelper(cacheManager);
    }
    
    /**
     * Build base RedisCacheConfiguration with:
     * - JSON value serializer
     * - TTL from properties
     * - Dynamic tenant-aware key prefix when multi-tenancy is enabled
     */
    private RedisCacheConfiguration baseRedisConfig(GenericJackson2JsonRedisSerializer json) {
        CacheProperties.Redis r = cacheProperties.getRedis();
        
        RedisCacheConfiguration base = RedisCacheConfiguration.defaultCacheConfig();
        if (!r.isCacheNullValues()) {
            base = base.disableCachingNullValues();
        }
        
        // Serializer & TTL
        base = base
                .serializeKeysWith(RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(json))
                .entryTtl(safeTtl(r.getDefaultTtl()));
        
        // Tenant-aware prefix
        if (CoreUtils.isMultiTenantEnabled()) {
            base = base.computePrefixWith(tenantAwarePrefix());
            return base;
        }
        
        // Single-tenant prefix
        if (cacheProperties.isUseKeyPrefix() && StringUtils.hasText(cacheProperties.getKeyPrefix())) {
            base = base.prefixCacheNameWith(cacheProperties.getKeyPrefix() + cacheProperties.getKeySeparator());
        } else if (!cacheProperties.isUseKeyPrefix()) {
            base = base.disableKeyPrefix();
        }
        
        return base;
    }
    
    /**
     * Build a tenant-aware CacheKeyPrefix.
     * Format: {tenant}::{optionalKeyPrefix}{cacheName}::
     *
     * <p>Examples:</p>
     * <ul>
     *   <li>tenant="evn01", keyPrefix="app"  → {@code "evn01::app::users::"}</li>
     *   <li>tenant="evn01", no keyPrefix     → {@code "evn01::users::"}</li>
     *   <li>tenant empty/null (fallback)     → {@code "default::users::"}</li>
     * </ul>
     */
    private CacheKeyPrefix tenantAwarePrefix() {
        final String keySeparator = cacheProperties.getKeySeparator();
        final String keyPrefix = cacheProperties.getKeyPrefix();
        final String optPrefix = (cacheProperties.isUseKeyPrefix() && StringUtils.hasText(keyPrefix))
                ? (keyPrefix + keySeparator)
                : "";
        
        return cacheName -> {
            String tenant = CoreUtils.getTenantId();
            String tenantPart = (StringUtils.hasText(tenant) ? tenant : "default") + keySeparator;
            return tenantPart + optPrefix + cacheName + keySeparator;
        };
    }
    
    // endregion
    
    // region InMem (Caffeine) CacheManager
    
    @Bean(name = CacheManagerNames.IN_MEM)
    @ConditionalOnMissingBean(name = CacheManagerNames.IN_MEM)
    @ConditionalOnProperty(prefix = "cache.inmem", name = "enabled", havingValue = "true", matchIfMissing = true)
    public CacheManager inMemCacheManager() {
        CustomCaffeineCacheManager manager = new CustomCaffeineCacheManager(cacheProperties.getInmem());
        
        manager.setKeyPrefixing(cacheProperties.isUseKeyPrefix(), cacheProperties.getKeyPrefix(), cacheProperties.getKeySeparator());
        
        if (cacheProperties.getCacheNames() != null && !cacheProperties.getCacheNames().isEmpty()) {
            manager.setCacheNames(cacheProperties.getCacheNames());
        }
        
        return manager;
    }
    
    @Bean(name = CacheBeanNames.IN_MEM_CACHE_HELPER)
    @ConditionalOnMissingBean(name = CacheBeanNames.IN_MEM_CACHE_HELPER)
    @ConditionalOnBean(name = CacheManagerNames.IN_MEM)
    public InMemCacheHelper inMemCacheHelper(@Qualifier(CacheManagerNames.IN_MEM) CacheManager cacheManager) {
        return new InMemCacheHelper(cacheManager);
    }
    
    // endregion
    
    // region Primary Selection
    
    /**
     * Expose a single {@code @Primary} CacheManager bean named {@code cacheManager}.
     * Picks between {@code inMemCacheManager} and {@code redisCacheManager} per {@code cache.primary}.
     * If none are available, returns {@link NoOpCacheManager}.
     */
    @Bean
    @Primary
    public CacheManager cacheManager(@Nullable @Qualifier(CacheManagerNames.IN_MEM) CacheManager inMemCacheManager,
                                     @Nullable @Qualifier(CacheManagerNames.REDIS) CacheManager redisCacheManager) {
        boolean hasInMem = inMemCacheManager != null;
        boolean hasRedis = redisCacheManager != null;
        
        if (hasInMem && hasRedis) {
            return cacheProperties.getPrimary() == CacheProperties.Primary.REDIS
                    ? redisCacheManager
                    : inMemCacheManager;
        }
        if (hasInMem) {
            return inMemCacheManager;
        }
        if (hasRedis) {
            return redisCacheManager;
        }
        
        return new NoOpCacheManager();
    }
    
    // endregion
    
    // region Helpers
    
    private static Duration safeTtl(Duration ttl) {
        if (ttl == null || ttl.isNegative()) {
            return Duration.ZERO; // no expiration
        }
        return ttl;
    }
    
    // endregion
}
