package com.fis.integration.reliability;

import com.fis.cache.helper.RedisHelper;
import com.fis.integration.config.properties.IntegrationProperties;
import com.fis.integration.constants.IntegrationCacheKeys;
import com.fis.integration.model.IntegrationResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * Chống xử lý trùng theo (endpointCode + idempotencyKey) dùng Redis:
 * lock (SET NX PX) khi bắt đầu + cache kết quả để lần gọi trùng trả lại ngay.
 *
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotencyGuard {

    private final RedisHelper redisHelper;
    private final IntegrationProperties properties;

    /** Kết quả đã lưu trước đó (nếu có) → gọi trùng. */
    public Optional<IntegrationResult> findCached(String code, String key) {
        String resultKey = IntegrationCacheKeys.idemResult(properties.getIdempotency().getKeyPrefix(), code, key);
        return redisHelper.get(resultKey, IntegrationResult.class);
    }

    /** Thử giữ chỗ xử lý; true nếu giành được (chưa có ai xử lý key này). */
    public boolean acquire(String code, String key, String owner) {
        String lockKey = IntegrationCacheKeys.idemLock(properties.getIdempotency().getKeyPrefix(), code, key);
        Duration ttl = Duration.ofSeconds(properties.getIdempotency().getTtlSeconds());
        return redisHelper.tryLock(lockKey, owner, ttl);
    }

    /** Nhả lock để cho phép thử lại/replay khi xử lý lỗi. */
    public void release(String code, String key, String owner) {
        String lockKey = IntegrationCacheKeys.idemLock(properties.getIdempotency().getKeyPrefix(), code, key);
        try {
            redisHelper.unlock(lockKey, owner);
        } catch (Exception ex) {
            log.debug("Nhả idempotency lock lỗi: {}", ex.getMessage());
        }
    }

    /** Lưu kết quả thành công để phục vụ gọi trùng. */
    public void storeResult(String code, String key, IntegrationResult result) {
        String resultKey = IntegrationCacheKeys.idemResult(properties.getIdempotency().getKeyPrefix(), code, key);
        Duration ttl = Duration.ofSeconds(properties.getIdempotency().getTtlSeconds());
        try {
            redisHelper.set(resultKey, result, ttl);
        } catch (Exception ex) {
            log.warn("Không cache được kết quả idempotent: {}", ex.getMessage());
        }
    }
}
