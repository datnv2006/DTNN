package com.fis.cache.config;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.context.annotation.Configuration;

/**
 * @author Phuc Vu Minh
 * @since 23/08/2025
 */
@Configuration
@EnableAutoConfiguration(exclude = {
        RedisAutoConfiguration.class,
        RedisRepositoriesAutoConfiguration.class
})
@ConditionalOnProperty(prefix = "cache.redis", name = "disable-auto-config", havingValue = "true", matchIfMissing = true)
public class DisableRedisAutoConfig {

}
