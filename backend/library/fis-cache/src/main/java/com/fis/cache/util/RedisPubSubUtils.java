package com.fis.cache.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.core.RedisTemplate;

import java.nio.charset.StandardCharsets;

/**
 * @author Phuc Vu Minh
 * @since 10/11/2025
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RedisPubSubUtils {
    
    /**
     * Converts a Redis {@link Message} payload into an object of the specified type.
     *
     * <p>Tries Redis serializer first, then falls back to JSON deserialization
     * using {@link ObjectMapper}.</p>
     *
     * @param redisTemplate Redis template providing serializer
     * @param objectMapper  Jackson object mapper
     * @param message       Raw Redis message
     * @param targetType    Target class type to deserialize into
     * @param <T>           Type parameter for target object
     * @return Deserialized object or {@code null} if conversion fails
     */
    public static <T> T convert(RedisTemplate<String, Object> redisTemplate,
                                ObjectMapper objectMapper,
                                Message message,
                                Class<T> targetType) {
        if (message == null || targetType == null) {
            return null;
        }
        
        // Try Redis serializer first
        try {
            Object deserialized = redisTemplate.getValueSerializer().deserialize(message.getBody());
            if (targetType.isInstance(deserialized)) {
                return targetType.cast(deserialized);
            }
        } catch (Exception e) {
            log.trace("Redis serializer failed for type {}: {}", targetType.getSimpleName(), e.getMessage());
        }
        
        // Fallback to JSON
        try {
            String payload = new String(message.getBody(), StandardCharsets.UTF_8);
            return objectMapper.readValue(payload, targetType);
        } catch (Exception e) {
            log.warn("Failed to convert Redis message to type {}: {}", targetType.getSimpleName(), e.getMessage());
            return null;
        }
    }
}
