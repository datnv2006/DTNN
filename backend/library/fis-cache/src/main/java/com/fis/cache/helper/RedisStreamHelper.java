package com.fis.cache.helper;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.lettuce.core.RedisBusyException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.DataType;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisStreamCommands;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;
import org.springframework.data.redis.stream.Subscription;
import org.springframework.lang.NonNull;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Helper for Redis Streams built on top of RedisTemplate<String, Object>.
 * <p>
 * Design:
 * <ul>
 *   <li>Messages are appended via XADD with a single field {@code "data"} containing a JSON string.</li>
 *   <li>Group consumers are registered on a shared {@link StreamMessageListenerContainer}.</li>
 *   <li>ACK is manual: the message is acknowledged only when the handler returns {@code true}.</li>
 * </ul>
 * Keep it simple and interoperable across services.
 *
 * @author Phuc Vu Minh
 * @since 23/09/2025
 */
@Slf4j
@RequiredArgsConstructor
public class RedisStreamHelper {
    
    private final RedisTemplate<String, Object> redisTemplate;
    private final StreamMessageListenerContainer<String, MapRecord<String, String, String>> container;
    private final ObjectMapper objectMapper;
    
    /**
     * Track active subscriptions by composite key "stream|group|consumer".
     */
    private final Map<String, Subscription> subscriptions = new ConcurrentHashMap<>();
    
    /**
     * Append a JSON-serialized payload to a stream (XADD).
     * The JSON string is stored under a single field named {@code "data"}.
     *
     * @param stream  stream key (e.g., "user-events")
     * @param payload POJO to be serialized as JSON
     * @return created RecordId string, or {@code null} if XADD failed
     */
    public String appendJson(@NonNull String stream, @NonNull Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            MapRecord<String, String, String> rec = StreamRecords
                    .mapBacked(Map.of("data", json))
                    .withStreamKey(stream);
            RecordId id = redisTemplate.opsForStream().add(rec);
            return id != null ? id.getValue() : null;
        } catch (Exception ex) {
            log.error("XADD failed: stream={}, err={}", stream, ex.getMessage(), ex);
            return null;
        }
    }
    
    /**
     * Append payload as JSON under field "data" and enforce MAXLEN retention at write time.
     *
     * @param stream  stream key
     * @param payload POJO to serialize as JSON
     * @param maxLen  max number of entries to retain (must be >= 1)
     * @return created record id string, or null on failure
     */
    public String appendJsonWithMaxlen(@NonNull String stream,
                                       @NonNull Object payload,
                                       long maxLen) {
        if (maxLen < 1) {
            return appendJson(stream, payload);
        }
        try {
            String json = objectMapper.writeValueAsString(payload);
            MapRecord<String, String, String> rec = StreamRecords.mapBacked(Map.of("data", json)).withStreamKey(stream);
            
            RedisStreamCommands.XAddOptions opts = RedisStreamCommands.XAddOptions.maxlen(maxLen);
            
            RecordId id = redisTemplate.opsForStream().add(rec, opts);
            return id != null ? id.getValue() : null;
        } catch (Exception ex) {
            log.error("XADD MAXLEN failed: stream={} err={}", stream, ex.getMessage(), ex);
            return null;
        }
    }
    
    /**
     * Append payload as JSON and enforce time-based retention at write time via MINID.
     *
     * @param stream       stream key
     * @param payload      POJO to serialize
     * @param minIdMsEpoch minimum timestamp (ms epoch) to keep (e.g., now - 7 days)
     * @return created record id string, or null on failure
     */
    public String appendJsonWithMinIdRetention(@NonNull String stream,
                                               @NonNull Object payload,
                                               long minIdMsEpoch) {
        RecordId minId = RecordId.of(minIdMsEpoch + "-0");
        return xaddJsonWithMinId(stream, payload, minId, "");
    }
    
    /**
     * Append payload as JSON and enforce time-based retention via MINID boundary.
     * <p>
     * It keeps only entries with id &gt;= {@code now - keepWindow}, evaluated at write time.
     * This does <b>not</b> delete consumer groups or PEL (safer than key TTL).
     *
     * @param stream     stream key
     * @param payload    POJO to serialize (stored under "data" field as JSON string)
     * @param keepWindow how long data should be retained (e.g., {@code Duration.ofDays(30)})
     * @return created record id string, or {@code null} on failure
     */
    public String appendJsonWithMinIdRetention(@NonNull String stream,
                                               @NonNull Object payload,
                                               @NonNull Duration keepWindow) {
        // Guard: if keepWindow is zero/negative -> fall back to normal append (no MINID trimming).
        if (keepWindow.isZero() || keepWindow.isNegative()) {
            return appendJson(stream, payload);
        }
        
        // Threshold = now - keepWindow  -> keep entries whose id >= threshold
        long thresholdMs = Instant.now().minus(keepWindow).toEpochMilli();
        RecordId minId = RecordId.of(thresholdMs + "-0");
        return xaddJsonWithMinId(stream, payload, minId, " (Duration)");
    }
    
    /**
     * Trim a stream by MAXLEN using XTRIM.
     *
     * @param stream      stream key
     * @param maxLen      max number of entries to retain (>=1)
     * @param approximate true -> use approximate (~) for performance; false -> exact
     * @return number of removed entries (best-effort with approximate)
     */
    public long trimByMaxlen(@NonNull String stream, long maxLen, boolean approximate) {
        if (maxLen < 1) {
            return 0L;
        }
        try {
            Long result = redisTemplate.opsForStream().trim(stream, maxLen, approximate);
            return result != null ? result : 0L;
        } catch (Exception ex) {
            log.error("XTRIM MAXLEN failed: stream={} err={}", stream, ex.getMessage(), ex);
            return 0L;
        }
    }
    
    /**
     * Convenience overload for trim with approximate=true.
     */
    public long trimByMaxlen(@NonNull String stream, long maxLen) {
        return trimByMaxlen(stream, maxLen, true);
    }
    
    /**
     * Delete the entire Redis Stream key (DEL).
     * WARNING: This removes all entries, consumer groups, and PEL. Use with care.
     *
     * @param stream                stream key to delete
     * @param cancelActiveListeners if true, cancel local subscriptions bound to this stream first
     * @return true if the key was removed; false if not exist or failed
     */
    public boolean deleteStream(@NonNull String stream, boolean cancelActiveListeners) {
        try {
            if (cancelActiveListeners) {
                subscriptions.entrySet().removeIf(e -> {
                    String k = e.getKey(); // "stream|group|consumer"
                    if (k.startsWith(stream + "|")) {
                        try {
                            e.getValue().cancel();
                        } catch (Exception ex) {
                            log.warn("Cancel subscription failed: key={}, err={}", k, ex.getMessage());
                        }
                        return true;
                    }
                    return false;
                });
            }
            return redisTemplate.delete(stream);
        } catch (Exception ex) {
            log.error("Delete stream failed: stream={} err={}", stream, ex.getMessage(), ex);
            return false;
        }
    }
    
    /**
     * Convenience overload: delete stream and cancel active listeners.
     */
    public boolean deleteStream(@NonNull String stream) {
        return deleteStream(stream, true);
    }
    
    /**
     * Create a consumer group if it does not exist (XGROUP CREATE stream group $ MKSTREAM).
     * Uses {@link ReadOffset#latest()} as group start offset.
     *
     * @param stream stream key
     * @param group  group name
     * @return {@code true} if created or already exists; {@code false} if creation failed
     */
    public boolean createGroupIfAbsent(@NonNull String stream, @NonNull String group) {
        try {
            StreamOperations<String, Object, Object> ops = redisTemplate.opsForStream();
            
            // Fast path: check if the group already exists (XINFO GROUPS).
            var groups = ops.groups(stream); // XINFO GROUPS
            if (groups.stream().anyMatch(g -> group.equals(g.groupName()))) {
                // Normal case: group already exists -> no need to log an error
                log.debug("Stream group already exists: stream={}, group={}", stream, group);
                return true;
            }
            
            // Create the group
            ops.createGroup(stream, ReadOffset.latest(), group);
            log.info("Created stream group: stream={}, group={}", stream, group);
            return true;
            
        } catch (DataAccessException ex) {
            if (isBusyGroup(ex)) {
                log.debug("Stream group concurrently created by another node: stream={}, group={}", stream, group);
                return true;
            }
            log.error("Create group failed: stream={}, group={}, err={}", stream, group, ex.getMessage(), ex);
            return false;
        } catch (Exception ex) {
            log.error("Create group failed: stream={}, group={}, err={}", stream, group, ex.getMessage(), ex);
            return false;
        }
    }
    
    /**
     * Ensure the Redis Stream key exists without adding a dummy entry.
     */
    public boolean ensureStreamExists(@NonNull String stream) {
        try {
            Boolean ok = redisTemplate.execute(
                    (RedisConnection connection) -> {
                        // Serialize key using template's string serializer
                        RedisSerializer<String> keySer = redisTemplate.getStringSerializer();
                        byte[] key = keySer.serialize(stream);
                        if (key == null) {
                            return Boolean.FALSE;
                        }
                        
                        // Key type check: STREAM => OK; WRONGTYPE => fail; NONE => create
                        DataType type = connection.keyCommands().type(key);
                        if (DataType.STREAM.equals(type)) {
                            return Boolean.TRUE;
                        }
                        if (!DataType.NONE.equals(type)) {
                            // Exists but not a stream
                            log.error("Key exists with wrong type: stream={}, type={}", stream, type);
                            return Boolean.FALSE;
                        }
                        
                        // Create via MKSTREAM using a temporary group, then clean it up
                        String tmpGroup = "__init__:" + Instant.now().toEpochMilli();
                        try {
                            connection.streamCommands()
                                    .xGroupCreate(key, tmpGroup, ReadOffset.latest(), true /* MKSTREAM */);
                            // Best-effort cleanup
                            connection.streamCommands().xGroupDestroy(key, tmpGroup);
                            return Boolean.TRUE;
                        } catch (Exception ex) {
                            if (isBusyGroup(ex)) {
                                // Race: someone else created concurrently
                                return Boolean.TRUE;
                            }
                            log.error("MKSTREAM init failed: stream={} err={}", stream, ex.getMessage(), ex);
                            return Boolean.FALSE;
                        }
                    }
            );
            
            return Boolean.TRUE.equals(ok);
        } catch (Exception ex) {
            log.error("Ensure stream exists failed: stream={} err={}", stream, ex.getMessage(), ex);
            return false;
        }
    }
    
    /**
     * Ensure both the stream and the consumer group exist before subscription.
     * <p>
     * Steps:
     * <ol>
     *   <li>Ensure the stream key is present (create if absent via MKSTREAM).</li>
     *   <li>Create the consumer group if it does not exist (idempotent, BUSYGROUP tolerated).</li>
     * </ol>
     *
     * @param stream stream key
     * @param group  group name
     * @return true if both exist (created or already present); false otherwise
     */
    public boolean ensureStreamAndGroup(@NonNull String stream, @NonNull String group) {
        if (!ensureStreamExists(stream)) {
            return false;
        }
        return createGroupIfAbsent(stream, group);
    }
    
    /**
     * Register a listener for a consumer in a group (XREADGROUP).
     * The handler is invoked with the deserialized object of type {@code T} from field {@code "data"}.
     * When the handler returns {@code true}, the message is XACK-ed.
     *
     * <p>Idempotent: re-registering the same (stream, group, consumer) is a no-op.</p>
     *
     * @param stream   stream key
     * @param group    group name
     * @param consumer consumer name (e.g., instance-id)
     * @param type     target class for JSON deserialization
     * @param handler  business handler; {@code true} -> ACK; {@code false} -> keep in PEL
     * @param <T>      payload type
     * @return {@code true} if registered (or already registered), {@code false} on failure
     */
    public <T> boolean registerJsonListener(@NonNull String stream,
                                            @NonNull String group,
                                            @NonNull String consumer,
                                            @NonNull Class<T> type,
                                            @NonNull Predicate<T> handler) {
        
        String key = compositeKey(stream, group, consumer);
        if (subscriptions.containsKey(key)) {
            return true;
        }
        if (!ensureStreamAndGroup(stream, group)) {
            log.error("Ensure stream/group failed: stream={}, group={}", stream, group);
            return false;
        }
        
        // Read from last consumed for this consumer in the group
        StreamOffset<String> offset = StreamOffset.create(stream, ReadOffset.lastConsumed());
        
        Subscription sub = container.receive(
                Consumer.from(group, consumer),
                offset,
                message -> {
                    String json = Optional.ofNullable(message.getValue().get("data")).orElse("");
                    boolean ok = handleSafely(json, type, handler);
                    if (ok) {
                        // Manual ACK
                        redisTemplate.opsForStream().acknowledge(stream, group, message.getId());
                    }
                }
        );
        
        subscriptions.put(key, sub);
        log.info("Registered stream listener: stream={}, group={}, consumer={}", stream, group, consumer);
        return true;
    }
    
    /**
     * Cancel and remove a previously registered listener.
     *
     * @param stream   stream key
     * @param group    group name
     * @param consumer consumer name
     * @return {@code true} if a subscription was found and cancelled
     */
    public boolean unregisterListener(@NonNull String stream, @NonNull String group, @NonNull String consumer) {
        String key = compositeKey(stream, group, consumer);
        Subscription sub = subscriptions.remove(key);
        if (sub != null) {
            sub.cancel();
            log.info("Unregistered stream listener: stream={}, group={}, consumer={}", stream, group, consumer);
            return true;
        }
        return false;
    }
    
    // region Internals
    
    /**
     * Safely decode JSON (or a quoted JSON string) and invoke the handler.
     * The handler is a {@link Predicate} whose {@code true} result indicates ACK.
     *
     * @param raw     raw "data" field from stream record
     * @param type    target type to deserialize into
     * @param handler predicate that returns {@code true} to ACK
     * @return {@code true} if handler returns true; {@code false} on failures or handler=false
     */
    private <T> boolean handleSafely(String raw, Class<T> type, Predicate<T> handler) {
        try {
            // Raw input may be a quoted JSON string: "\"{\\\"id\\\":2,...}\""
            String content = Objects.toString(raw, "");
            
            // If the first/last char is a quote -> likely a quoted JSON string
            if (isQuotedJson(content)) {
                // Unwrap: "\"{\\\"id\\\":2}\"" -> "{ \"id\": 2 }"
                content = objectMapper.readValue(content, String.class);
            }
            
            // At this point, content should be a real JSON object/array -> parse to T
            T obj = objectMapper.readValue(content, type);
            
            // Invoke handler; only acknowledge if true
            return handler.test(obj);
        } catch (Exception ex) {
            log.error("Handle message failed: type={}, err={}", type.getSimpleName(), ex.getMessage(), ex);
            return false;
        }
    }
    
    /**
     * Check whether a string looks like a JSON value wrapped in double quotes.
     * The first significant (non-ASCII-space) char inside the quotes must be '{' or '['.
     *
     * @param s input string
     * @return true if it appears to be a quoted JSON, false otherwise
     */
    private static boolean isQuotedJson(String s) {
        if (!hasWrappingQuotes(s)) {
            return false;
        }
        
        // Quick path: if the 2nd char is '{' or '[', it's definitely quoted JSON
        if (s.length() >= 4) {
            char c1 = s.charAt(1);
            if (c1 == '{' || c1 == '[') {
                return true;
            }
            // If the 2nd char is already significant (non-space), it cannot start a JSON value
            if (isSignificant(c1)) {
                return false;
            }
        }
        
        // Find the first significant char inside the surrounding quotes
        char firstSig = firstSignificantCharInsideQuotes(s);
        return firstSig == '{' || firstSig == '[';
    }
    
    /**
     * @return true if the string has at least 2 chars and is wrapped by double quotes.
     */
    private static boolean hasWrappingQuotes(String s) {
        if (s == null || s.length() < 2) {
            return false;
        }
        int last = s.length() - 1;
        return s.charAt(0) == '"' && s.charAt(last) == '"';
    }
    
    private static boolean isSignificant(char ch) {
        return ch > ' ';
    }
    
    /**
     * Return the first non-ASCII-space char strictly inside the quotes.
     * Scans indices [1 .. length-2]. Returns '\0' if none is found.
     *
     * @param s input string with wrapping quotes already validated
     * @return first significant char or '\0'
     */
    private static char firstSignificantCharInsideQuotes(String s) {
        int last = s.length() - 1; // Index of the closing quote
        for (int i = 1; i < last; i++) {
            char ch = s.charAt(i);
            if (isSignificant(ch)) {
                return ch;
            }
        }
        return '\0';
    }
    
    private static boolean isBusyGroup(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof RedisBusyException) {
                return true;
            }
            String msg = t.getMessage();
            if (msg != null && msg.contains("BUSYGROUP")) {
                return true;
            }
        }
        return false;
    }
    
    private String xaddJsonWithMinId(@NonNull String stream,
                                     @NonNull Object payload,
                                     @NonNull RecordId minId,
                                     @NonNull String logHint) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            
            RedisStreamCommands.XAddOptions options =
                    RedisStreamCommands.XAddOptions.none().minId(minId);
            
            MapRecord<String, String, String> rec = StreamRecords
                    .mapBacked(Map.of("data", json))
                    .withStreamKey(stream);
            
            RecordId id = redisTemplate.opsForStream().add(rec, options);
            return (id != null ? id.getValue() : null);
        } catch (Exception ex) {
            log.error("XADD MINID{} failed: stream={} err={}", logHint, stream, ex.getMessage(), ex);
            return null;
        }
    }
    
    private static String compositeKey(String stream, String group, String consumer) {
        return stream + "|" + group + "|" + consumer;
    }
    
    // endregion
}
