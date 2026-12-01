package com.fis.cache.helper;

import org.springframework.data.redis.connection.RedisServerCommands;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.util.CollectionUtils;

import java.time.Duration;
import java.util.*;

/**
 * @author Phuc Vu Minh
 * @since 24/08/2025
 */
public record RedisHelper(RedisTemplate<String, Object> redis) {
    
    // region Key - Value
    
    /**
     * Set value.
     */
    public void set(@NonNull String key, @NonNull Object value) {
        set(key, value, null);
    }
    
    /**
     * Set value with optional TTL.
     */
    public void set(@NonNull String key, @NonNull Object value, @Nullable Duration ttl) {
        if (ttl == null) {
            redis.opsForValue().set(key, value);
        } else {
            redis.opsForValue().set(key, value, ttl);
        }
    }
    
    /**
     * Get value by key.
     */
    public Object get(@NonNull String key) {
        return redis.opsForValue().get(key);
    }
    
    /**
     * Get value by key and cast.
     */
    public <T> Optional<T> get(@NonNull String key, @NonNull Class<T> type) {
        Object v = get(key);
        return safeCast(v, type);
    }
    
    /**
     * Delete key.
     */
    public boolean del(@NonNull String key) {
        return Boolean.TRUE.equals(redis.delete(key));
    }
    
    /**
     * Increment numeric value by delta.
     */
    public long incrBy(@NonNull String key, long delta) {
        Long v = redis.opsForValue().increment(key, delta);
        return v == null ? 0L : v;
    }
    
    /**
     * Set expiration for a key.
     */
    public boolean expire(@NonNull String key, @NonNull Duration ttl) {
        Boolean res = redis.expire(key, ttl);
        return Boolean.TRUE.equals(res);
    }
    
    // endregion
    
    // region Topic (Pub/Sub)
    
    /**
     * Publish a message to a channel (topic).
     *
     * @return number of clients that received the message (when broker returns it),
     * or {@code null} if not available.
     */
    public Long publish(@NonNull String channel, Object message) {
        return redis.convertAndSend(channel, message);
    }
    
    // endregion
    
    // region Queue (List-Based FIFO)
    
    /**
     * Push an item into a FIFO queue (LPUSH).
     */
    public void queuePush(@NonNull String queueKey, Object value) {
        redis.opsForList().leftPush(queueKey, value);
    }
    
    /**
     * Push many items into a FIFO queue (LPUSH) in one call.
     */
    public void queuePushAll(@NonNull String queueKey, Collection<?> values) {
        if (CollectionUtils.isEmpty(values)) {
            return;
        }
        redis.opsForList().leftPushAll(queueKey, values.toArray());
    }
    
    /**
     * Pop one item from a FIFO queue (RPOP).
     */
    @Nullable
    public Object queuePop(@NonNull String queueKey) {
        return redis.opsForList().rightPop(queueKey);
    }
    
    /**
     * Pop one item from a FIFO queue (RPOP) and cast to type.
     */
    public <T> Optional<T> queuePop(@NonNull String queueKey, @NonNull Class<T> type) {
        Object v = queuePop(queueKey);
        return safeCast(v, type);
    }
    
    /**
     * Pop all items from a FIFO queue (RPOP until empty).
     */
    public <T> List<T> queuePopAll(@NonNull String queueKey, @NonNull Class<T> type) {
        List<T> result = new ArrayList<>();
        Object v;
        while ((v = queuePop(queueKey)) != null) {
            if (type.isInstance(v)) {
                result.add(type.cast(v));
            }
        }
        return result;
    }
    
    /**
     * Pop all items from a FIFO queue (RPOP until empty).
     */
    public List<Object> queuePopAll(@NonNull String queueKey) {
        List<Object> result = new ArrayList<>();
        Object v;
        while ((v = queuePop(queueKey)) != null) {
            result.add(v);
        }
        return result;
    }
    
    /**
     * Blocking pop with timeout (BRPOP).
     */
    @Nullable
    public Object queuePopBlocking(@NonNull String queueKey, @NonNull Duration timeout) {
        return redis.opsForList().rightPop(queueKey, timeout);
    }
    
    /**
     * Blocking pop with timeout (BRPOP) and cast to type.
     */
    public <T> Optional<T> queuePopBlocking(@NonNull String queueKey, @NonNull Duration timeout, @NonNull Class<T> type) {
        Object v = queuePopBlocking(queueKey, timeout);
        return safeCast(v, type);
    }
    
    /**
     * Current queue size (LLEN).
     */
    public long queueSize(@NonNull String queueKey) {
        Long len = redis.opsForList().size(queueKey);
        return len == null ? 0L : len;
    }
    
    /**
     * Clear all items in a queue.
     */
    public boolean queueClear(@NonNull String queueKey) {
        return Boolean.TRUE.equals(redis.delete(queueKey));
    }
    
    // endregion
    
    // region Delayed Queue (ZSET)
    
    /**
     * Enqueue an item to a delayed queue using ZSET with <b>availableAtMillis</b> as score.
     *
     * @param zsetKey           sorted set key
     * @param value             payload (serialized by RedisTemplate)
     * @param availableAtMillis epoch millis when the item becomes available for consumption
     */
    public boolean delayedEnqueue(@NonNull String zsetKey, Object value, long availableAtMillis) {
        Boolean res = redis.opsForZSet().add(zsetKey, value, availableAtMillis);
        return Boolean.TRUE.equals(res);
    }
    
    /**
     * Dequeue at most {@code max} items that are due (score <= now).
     * Items are removed atomically after retrieval.
     *
     * @param zsetKey Redis sorted set key
     * @param max     Maximum number of items to dequeue
     * @param type    Expected class type of items
     * @return List of items of given type (may be empty). Values not matching type are skipped.
     */
    @NonNull
    public <T> List<T> delayedDequeueDue(@NonNull String zsetKey, int max, @NonNull Class<T> type) {
        long now = System.currentTimeMillis();
        Set<Object> due = redis.opsForZSet().rangeByScore(zsetKey, 0, now, 0, max);
        if (CollectionUtils.isEmpty(due)) {
            return Collections.emptyList();
        }
        
        // Convert and filter
        List<T> result = new ArrayList<>();
        for (Object obj : due) {
            safeCast(obj, type).ifPresent(result::add);
        }
        
        // Remove fetched items atomically
        redis.opsForZSet().remove(zsetKey, due.toArray());
        return result;
    }
    
    // endregion
    
    // region Hash
    
    /**
     * HSET key field value.
     */
    public void hashSet(@NonNull String key, @NonNull String field, Object value) {
        redis.opsForHash().put(key, field, value);
    }
    
    /**
     * HGET key field.
     */
    public Object hashGet(@NonNull String key, @NonNull String field) {
        return redis.opsForHash().get(key, field);
    }
    
    /**
     * HGET key field with cast.
     */
    public <T> Optional<T> hashGet(@NonNull String key, @NonNull String field, @NonNull Class<T> type) {
        Object v = hashGet(key, field);
        return safeCast(v, type);
    }
    
    /**
     * HDEL key fields...
     */
    public long hashDel(@NonNull String key, @NonNull String... fields) {
        return redis.opsForHash().delete(key, (Object[]) fields);
    }
    
    /**
     * HGETALL key
     */
    public Map<String, Object> hashGetAll(@NonNull String key) {
        Map<Object, Object> raw = redis.opsForHash().entries(key);
        if (raw.isEmpty()) {
            return Collections.emptyMap();
        }
        
        Map<String, Object> m = LinkedHashMap.newLinkedHashMap(raw.size());
        raw.forEach((k, v) -> m.put(String.valueOf(k), v));
        return m;
    }
    
    /**
     * HGETALL key and cast values to type.
     */
    @NonNull
    public <T> Map<String, T> hashGetAll(@NonNull String key, @NonNull Class<T> type) {
        Map<Object, Object> raw = redis.opsForHash().entries(key);
        if (raw.isEmpty()) {
            return Collections.emptyMap();
        }
        
        Map<String, T> result = LinkedHashMap.newLinkedHashMap(raw.size());
        raw.forEach((k, v) -> safeCast(v, type).ifPresent(val -> result.put(String.valueOf(k), val)));
        return result;
    }
    
    // endregion
    
    // region Set
    
    /**
     * Add one or more members to a Redis set.
     */
    public long setAdd(@NonNull String key, @NonNull Object... members) {
        Long c = redis.opsForSet().add(key, members);
        return c == null ? 0L : c;
    }
    
    /**
     * Remove one or more members from a Redis set.
     */
    public long setRemove(@NonNull String key, @NonNull Object... members) {
        Long c = redis.opsForSet().remove(key, members);
        return c == null ? 0L : c;
    }
    
    /**
     * Check if a member exists in a Redis set.
     */
    public boolean setIsMember(@NonNull String key, @NonNull Object member) {
        Boolean b = redis.opsForSet().isMember(key, member);
        return Boolean.TRUE.equals(b);
    }
    
    /**
     * Get all members of a Redis set.
     */
    public Set<Object> setMembers(@NonNull String key) {
        Set<Object> s = redis.opsForSet().members(key);
        return s == null ? Collections.emptySet() : s;
    }
    
    /**
     * Get all members of a Redis set and cast to given type.
     */
    public <T> Set<T> setMembers(@NonNull String key, @NonNull Class<T> type) {
        Set<Object> raw = redis.opsForSet().members(key);
        if (raw == null || raw.isEmpty()) {
            return Collections.emptySet();
        }
        
        Set<T> result = LinkedHashSet.newLinkedHashSet(raw.size());
        for (Object obj : raw) {
            safeCast(obj, type).ifPresent(result::add);
        }
        return result;
    }
    
    // endregion
    
    // region Distributed Lock
    
    /**
     * Try to acquire a distributed lock using SET NX PX.
     *
     * @param lockKey key of the lock
     * @param ownerId unique owner value (e.g., UUID). Must be provided again for unlock.
     * @param ttl     expiration to avoid deadlocks
     * @return true if acquired
     */
    public boolean tryLock(@NonNull String lockKey, @NonNull String ownerId, @NonNull Duration ttl) {
        Boolean ok = redis.opsForValue().setIfAbsent(lockKey, ownerId, ttl);
        return Boolean.TRUE.equals(ok);
    }
    
    /**
     * Release the lock if and only if current value equals {@code ownerId} (atomic via Lua).
     *
     * @return true if lock was released
     */
    public boolean unlock(@NonNull String lockKey, @NonNull String ownerId) {
        String script =
                "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                        "  return redis.call('del', KEYS[1]) " +
                        "else return 0 end";
        DefaultRedisScript<Long> lua = new DefaultRedisScript<>(script, Long.class);
        Long res = redis.execute(lua, Collections.singletonList(lockKey), ownerId);
        return res != null && res > 0;
    }
    
    /**
     * Refresh lock TTL if owned by {@code ownerId}.
     *
     * @return true if TTL updated
     */
    public boolean refreshLock(@NonNull String lockKey, @NonNull String ownerId, @NonNull Duration ttl) {
        String script =
                "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                        "  return redis.call('pexpire', KEYS[1], ARGV[2]) " +
                        "else return 0 end";
        DefaultRedisScript<Long> lua = new DefaultRedisScript<>(script, Long.class);
        Long res = redis.execute(lua, Collections.singletonList(lockKey), ownerId, String.valueOf(ttl.toMillis()));
        return res != null && res == 1L;
    }
    
    // endregion
    
    // region Admin
    
    /**
     * FLUSHDB on the currently selected database of this connection only.
     *
     * @return {@code true} if the command was issued without client-side errors.
     */
    public boolean flushDb() {
        return flushDb(false);
    }
    
    /**
     * FLUSHDB on the current DB of the current connection only, with sync mode control.
     *
     * @param async {@code true} to use ASYNC mode (non-blocking in Redis), {@code false} for SYNC.
     * @return {@code true} if the command was issued without client-side errors.
     */
    public boolean flushDb(boolean async) {
        try {
            RedisServerCommands.FlushOption option = async ? RedisServerCommands.FlushOption.ASYNC : RedisServerCommands.FlushOption.SYNC;
            Boolean ok = redis.execute((RedisCallback<Boolean>) connection -> {
                RedisServerCommands server = connection.serverCommands();
                server.flushDb(option);
                return Boolean.TRUE;
            });
            return Boolean.TRUE.equals(ok);
        } catch (Exception ignore) {
            return false;
        }
    }
    
    // endregion
    
    // region Utilities
    
    /**
     * Get server time in milliseconds (approx), useful for consistent scheduling.
     */
    public long serverTimeMillis() {
        // Fallback to client time when serverTime not available
        try {
            Long t = redis.getRequiredConnectionFactory().getConnection().serverCommands().time();
            return t != null ? t : System.currentTimeMillis();
        } catch (Exception ignore) {
            return System.currentTimeMillis();
        }
    }
    
    // endregion
    
    // region Private Methods
    
    private <T> Optional<T> safeCast(Object value, Class<T> type) {
        if (value == null) {
            return Optional.empty();
        }
        return type.isInstance(value) ? Optional.of(type.cast(value)) : Optional.empty();
    }
    
    // endregion
}
