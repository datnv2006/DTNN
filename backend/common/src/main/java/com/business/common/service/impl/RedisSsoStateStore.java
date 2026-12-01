package com.business.common.service.impl;

import com.business.common.config.SsoProperties;
import com.business.common.dto.SsoAuthState;
import com.business.common.service.SsoStateStore;
import com.fis.cache.helper.RedisHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Cài đặt {@link SsoStateStore} trên Redis.
 *
 * @author system
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "sso.api", name = "enabled", havingValue = "true")
public class RedisSsoStateStore implements SsoStateStore {

    private final RedisHelper redisHelper;
    private final SsoProperties ssoProperties;

    /**
     * {@code GETDEL} chỉ có từ Redis 6.2. Không kiểm được version lúc khởi động (khỏi thêm một lời
     * gọi mạng vào đường boot), nên thử một lần rồi nhớ kết quả.
     */
    private volatile boolean getDelSupported = true;

    @Override
    public void save(String state, SsoAuthState value) {
        redisHelper.set(key(state), value, ssoProperties.getStateTtl());
    }

    /**
     * {@inheritDoc}
     *
     * <p>Dùng {@code GETDEL} để đọc-và-xoá trong MỘT lệnh. Tách thành {@code GET} rồi {@code DEL}
     * để hở một khe: hai callback mang cùng {@code state} chạy song song thì cả hai đều đọc được
     * bản ghi trước khi lệnh xoá nào kịp chạy, tức là {@code state} dùng được hai lần — đúng cái
     * mà thiết kế "một lần" sinh ra để chặn.</p>
     */
    @Override
    public Optional<SsoAuthState> consume(String state) {
        String key = key(state);

        if (getDelSupported) {
            try {
                Object value = redisHelper.redis().opsForValue().getAndDelete(key);
                return value instanceof SsoAuthState found ? Optional.of(found) : Optional.empty();
            } catch (InvalidDataAccessApiUsageException | RedisSystemException e) {
                // Redis < 6.2 không có GETDEL. Hạ xuống GET + DEL và ghi WARN một lần: vẫn chạy
                // được, nhưng mất tính nguyên tử nói ở javadoc trên.
                getDelSupported = false;
                log.warn("Redis không hỗ trợ GETDEL (cần >= 6.2) — chuyển sang GET+DEL, "
                        + "state không còn tiêu thụ nguyên tử: {}", e.getMessage());
            }
        }

        Optional<SsoAuthState> found = redisHelper.get(key, SsoAuthState.class);
        found.ifPresent(v -> redisHelper.del(key));
        return found;
    }

    private String key(String state) {
        return ssoProperties.getStateKeyPrefix() + state;
    }
}
