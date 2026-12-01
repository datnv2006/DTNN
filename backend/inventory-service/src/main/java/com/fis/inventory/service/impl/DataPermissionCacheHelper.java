package com.fis.inventory.service.impl;

import com.fis.cache.helper.RedisHelper;
import com.fis.datapermission.constants.DataPermissionCacheKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Cache cho phân quyền dữ liệu — tách riêng vì có 2 mức tuổi thọ rất khác nhau.
 *
 * <ul>
 *   <li><b>Rule hiệu lực theo user</b> ({@code dp:eff:...}) — TTL 1 giờ, invalidate bằng "thế hệ":
 *       assignment/rule đổi -> INCR {@code dp:eff:gen:<entity>} -> mọi key thế hệ cũ bị bỏ, không
 *       cần liệt kê từng user.</li>
 *   <li><b>Tập bảng đang enforce</b> ({@code scopedEntities}) — được hỏi trên MỌI câu SQL nên có
 *       thêm 1 lớp cache in-process TTL ngắn để không đụng Redis mỗi statement.</li>
 * </ul>
 *
 * <p>Redis chết thì mọi method vẫn chạy (log WARN, trả empty/fallback) — không được chặn nghiệp vụ.
 *
 * @author system
 * @since 2026-08-04
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataPermissionCacheHelper {

    /** Key Redis cho tập bảng đang enforce (dùng chung mọi user). */
    private static final String SCOPED_ENTITIES_KEY = DataPermissionCacheKeys.PREFIX + "scoped:entities";
    private static final Duration SCOPED_ENTITIES_TTL = Duration.ofSeconds(60);

    /** Cache in-process cho scopedEntities — chống việc gọi Redis trên từng câu SQL. */
    private static final long LOCAL_TTL_MILLIS = 10_000L;

    private final ObjectProvider<RedisHelper> redisHelperProvider;

    private final AtomicReference<LocalSnapshot> localScoped = new AtomicReference<>();

    private record LocalSnapshot(Set<String> value, long expiresAtMillis) {
        boolean isFresh(long now) {
            return now < expiresAtMillis;
        }
    }

    // ------------------------------------------------------------ scoped entities

    /** Đọc tập bảng đang enforce từ cache (in-process -> Redis); empty = miss, phải tính từ DB. */
    public Optional<Set<String>> readScopedEntities() {
        LocalSnapshot snapshot = localScoped.get();
        if (snapshot != null && snapshot.isFresh(System.currentTimeMillis())) {
            return Optional.of(snapshot.value());
        }
        RedisHelper redis = redisHelperProvider.getIfAvailable();
        if (redis == null) {
            return Optional.empty();
        }
        try {
            Object cached = redis.get(SCOPED_ENTITIES_KEY);
            if (cached instanceof Iterable<?> iterable) {
                Set<String> value = toUpperSet(iterable);
                putLocal(value);
                return Optional.of(value);
            }
        } catch (Exception e) {
            log.warn("Đọc cache scoped-entities lỗi (bỏ qua): {}", e.getMessage());
        }
        return Optional.empty();
    }

    /** Ghi tập bảng đang enforce vào cả 2 lớp cache. */
    public void writeScopedEntities(Set<String> entities) {
        Set<String> value = entities == null ? Set.of() : entities;
        putLocal(value);
        RedisHelper redis = redisHelperProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.set(SCOPED_ENTITIES_KEY, new LinkedHashSet<>(value), SCOPED_ENTITIES_TTL);
        } catch (Exception e) {
            log.warn("Ghi cache scoped-entities lỗi (bỏ qua): {}", e.getMessage());
        }
    }

    /**
     * Xoá cache tập bảng — BẮT BUỘC gọi sau mọi thao tác ghi rule (thêm/sửa/xoá/đổi STATUS),
     * nếu không thì rule mới bật/tắt chỉ có hiệu lực sau khi TTL hết.
     */
    public void evictScopedEntities() {
        localScoped.set(null);
        RedisHelper redis = redisHelperProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.del(SCOPED_ENTITIES_KEY);
        } catch (Exception e) {
            log.warn("Xoá cache scoped-entities lỗi (bỏ qua): {}", e.getMessage());
        }
    }

    private void putLocal(Set<String> value) {
        localScoped.set(new LocalSnapshot(value, System.currentTimeMillis() + LOCAL_TTL_MILLIS));
    }

    private Set<String> toUpperSet(Iterable<?> iterable) {
        Set<String> value = new LinkedHashSet<>();
        for (Object item : iterable) {
            if (item != null) {
                value.add(String.valueOf(item).toUpperCase());
            }
        }
        return value;
    }

    // ------------------------------------------------------------ effective rules

    /** Khóa cache rule hiệu lực của 1 user cho 1 bảng, đã kèm "thế hệ" hiện tại. */
    public String effectiveRulesKey(String entityName, String userId) {
        return DataPermissionCacheKeys.effectiveRule(entityName, currentGeneration(entityName), userId);
    }

    public <T> T read(String key, Class<T> type) {
        RedisHelper redis = redisHelperProvider.getIfAvailable();
        if (redis == null) {
            return null;
        }
        try {
            return redis.get(key, type).orElse(null);
        } catch (Exception e) {
            log.warn("Đọc cache {} lỗi (bỏ qua): {}", key, e.getMessage());
            return null;
        }
    }

    public void write(String key, Object value) {
        RedisHelper redis = redisHelperProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.set(key, value, Duration.ofSeconds(DataPermissionCacheKeys.DEFAULT_TTL_SECONDS));
        } catch (Exception e) {
            log.warn("Ghi cache {} lỗi (bỏ qua): {}", key, e.getMessage());
        }
    }

    /**
     * Làm mất hiệu lực cache SAU KHI transaction commit.
     *
     * <p>BẮT BUỘC dùng thay cho việc gọi trực tiếp trong transaction: resolver đọc DB bằng
     * connection RIÊNG (không thấy dữ liệu chưa commit). Nếu bump thế hệ trước commit thì một request
     * xen vào giữa sẽ cache lại RULE CŨ dưới thế hệ MỚI — rule vừa tắt vẫn còn hiệu lực tới hết TTL
     * (1 giờ). Không có transaction đang chạy thì thực hiện ngay.
     */
    public void invalidateAfterCommit(String entityName, boolean evictScopedEntities) {
        Runnable action = () -> {
            if (evictScopedEntities) {
                evictScopedEntities();
            }
            if (entityName != null && !entityName.isBlank()) {
                bumpGeneration(entityName);
            }
        };
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
        // Bump thêm 1 lần ngay để cache của chính request này không dùng dữ liệu cũ.
        // Bump 2 lần vô hại (chỉ tăng số thế hệ); THIẾU lần sau commit mới là lỗi.
        action.run();
    }

    /**
     * Tăng "thế hệ" của 1 bảng — mọi key rule hiệu lực thế hệ cũ lập tức hết dùng.
     * Ưu tiên dùng {@link #invalidateAfterCommit} thay vì gọi trực tiếp trong transaction.
     */
    public void bumpGeneration(String entityName) {
        RedisHelper redis = redisHelperProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.incrBy(DataPermissionCacheKeys.effectiveGen(entityName), 1L);
        } catch (Exception e) {
            log.warn("Tăng thế hệ cache cho {} lỗi (bỏ qua): {}", entityName, e.getMessage());
        }
    }

    private long currentGeneration(String entityName) {
        RedisHelper redis = redisHelperProvider.getIfAvailable();
        if (redis == null) {
            return 0L;
        }
        try {
            Object value = redis.get(DataPermissionCacheKeys.effectiveGen(entityName));
            return value == null ? 0L : Long.parseLong(String.valueOf(value));
        } catch (Exception e) {
            log.warn("Đọc thế hệ cache cho {} lỗi (dùng 0): {}", entityName, e.getMessage());
            return 0L;
        }
    }
}
