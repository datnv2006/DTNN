package com.fis.messaging.service.impl;

import com.fis.core.util.CoreUtils;
import com.fis.messaging.config.properties.SseProperties;
import com.fis.messaging.service.SseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * @author Phuc Vu Minh
 * @since 10/11/2025
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "messaging.sse", name = "enabled", havingValue = "true")
public class SseServiceImpl implements SseService {
    
    private static final String DEFAULT_EVENT = "message";
    
    private final SseProperties properties;
    
    /**
     * Map: username -> (emitterId -> EmitterRef)
     */
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, EmitterRef>> registry = new ConcurrentHashMap<>();
    
    /**
     * Map: emitterId -> username
     */
    private final ConcurrentHashMap<String, String> emitterIndex = new ConcurrentHashMap<>();
    
    @Override
    public SseEmitter subscribe(String username) {
        return subscribe(username, null);
    }
    
    @Override
    public SseEmitter subscribe(String username, String emitterId) {
        // Resolve principal + emitter id
        String user = resolveUsername(username);
        String id = resolveEmitterId(emitterId);
        
        // Create emitter with configured timeout
        SseEmitter emitter = newEmitterWithConfig();
        
        // Register mapping and keep reverse-index consistent
        registerEmitter(user, id, emitter);
        
        // Wire lifecycle callbacks for auto-cleanup
        wireEmitterLifecycle(user, id, emitter);
        
        // Send init event (counted as activity) or fail fast
        initEmitterOrFail(user, id, emitter);
        
        log.debug("SSE subscribed: user={}, emitterId={}, totalEmitters={}", user, id, activeEmitters(user));
        return emitter;
    }
    
    @Override
    public void sendToUser(String username, Object payload) {
        sendToUserInternal(username, DEFAULT_EVENT, payload);
    }
    
    @Override
    public void sendToUser(String username, String eventName, Object payload) {
        String resolvedEvent = StringUtils.hasText(eventName) ? eventName : DEFAULT_EVENT;
        sendToUserInternal(username, resolvedEvent, payload);
    }
    
    @Override
    public int activeEmitters(String username) {
        ConcurrentHashMap<String, EmitterRef> m = registry.get(username);
        return m == null ? 0 : m.size();
    }
    
    @Override
    public boolean hasSubscriber(String username) {
        if (!StringUtils.hasText(username)) {
            return false;
        }
        ConcurrentHashMap<String, EmitterRef> m = registry.get(username);
        return m != null && !m.isEmpty();
    }
    
    @Override
    public void unsubscribe(String username) {
        String user = resolveUsername(username);
        ConcurrentHashMap<String, EmitterRef> m = registry.remove(user);
        if (m == null || m.isEmpty()) {
            log.debug("Unsubscribe all: no active emitters for user={}", user);
            return;
        }
        for (Map.Entry<String, EmitterRef> e : m.entrySet()) {
            emitterIndex.remove(e.getKey());
            safeComplete(e.getValue().emitter);
        }
        log.debug("SSE unsubscribed (all): user={}, removedEmitters={}", user, m.size());
    }
    
    @Override
    public boolean unsubscribeById(String username, String emitterId) {
        String user = emitterIndex.get(emitterId); // Prefer id -> username mapping
        if (!StringUtils.hasText(user)) {
            if (StringUtils.hasText(username)) {
                user = username; // Fallback only
            } else {
                log.debug("unsubscribeById: emitterId={} not found", emitterId);
                return false;
            }
        }
        
        ConcurrentHashMap<String, EmitterRef> m = registry.get(user);
        if (m == null) {
            emitterIndex.remove(emitterId);
            return false;
        }
        
        EmitterRef removed = m.remove(emitterId);
        emitterIndex.remove(emitterId);
        safeComplete(removed == null ? null : removed.emitter);
        
        if (m.isEmpty()) {
            registry.remove(user);
        }
        
        boolean ok = removed != null;
        log.debug("SSE unsubscribed (one): user={}, emitterId={}, success={}", user, emitterId, ok);
        return ok;
    }
    
    // region Scheduled Housekeeping
    
    @Scheduled(fixedDelayString = "#{@sseProperties.idleCheckInterval.toMillis()}")
    void evictIdleEmitters() {
        if (!properties.isIdleEvictEnabled()) {
            return;
        }
        
        Duration maxIdle = properties.getIdleEvictAfter();
        if (maxIdle == null || maxIdle.isNegative()) {
            return;
        }
        
        long now = System.currentTimeMillis();
        long maxIdleMs = maxIdle.toMillis();
        
        int removed = scanAndRemove((user, id, ref) -> (now - ref.lastActivityMs.get()) >= maxIdleMs);
        
        if (removed > 0) {
            log.debug("SSE idle-evict: removed {} idle emitters", removed);
        }
    }
    
    @Scheduled(fixedDelayString = "#{@sseProperties.heartbeatInterval.toMillis()}")
    void heartbeatEmitters() {
        if (!properties.isHeartbeatEnabled()) {
            return;
        }
        
        Duration interval = properties.getHeartbeatInterval();
        if (interval == null || interval.isNegative()) {
            return;
        }
        
        long now = System.currentTimeMillis();
        long thresholdMs = interval.toMillis();
        String event = resolveHeartbeatEventName();
        boolean countAsActivity = properties.isHeartbeatCountsAsActivity();
        
        AtomicInteger sent = new AtomicInteger(0);
        
        int removed = scanAndRemove((user, id, ref) -> {
            long idleFor = now - ref.lastActivityMs.get();
            if (idleFor < thresholdMs) {
                return false; // Not idle enough -> skip
            }
            try {
                Map<String, Object> hb = Map.of("ts", now, "emitterId", id, "username", user);
                ref.emitter.send(SseEmitter.event().name(event).id(UUID.randomUUID().toString()).data(hb));
                if (countAsActivity) {
                    ref.touchNow();
                }
                sent.incrementAndGet();
                return false; // Keep on success
            } catch (IOException ex) {
                log.error("SSE heartbeat failed for user={}", user, ex);
                return true; // Remove on failure
            }
        });
        
        if (sent.get() > 0 || removed > 0) {
            log.debug("SSE heartbeat: sent={}, removedOnFailure={}", sent.get(), removed);
        }
    }
    
    // endregion
    
    // region Internals
    
    private void sendToUserInternal(String username, String eventName, Object payload) {
        if (!StringUtils.hasText(username)) {
            log.warn("Attempt to send SSE with blank username. Ignored.");
            return;
        }
        
        ConcurrentHashMap<String, EmitterRef> m = registry.get(username);
        if (m == null || m.isEmpty()) {
            log.debug("No active SSE emitters for user={}, event={}, ignored.", username, eventName);
            return;
        }
        
        List<String> toRemove = new ArrayList<>();
        for (Map.Entry<String, EmitterRef> e : m.entrySet()) {
            String id = e.getKey();
            SseEmitter emitter = e.getValue().emitter;
            try {
                emitter.send(SseEmitter.event()
                        .name(eventName)
                        .id(UUID.randomUUID().toString())
                        .data(payload));
                e.getValue().touchNow(); // Successful app push => update last-activity
            } catch (IOException ex) {
                log.error("SSE emitter send failed for user={}", username, ex);
                toRemove.add(id);
            }
        }
        
        for (String id : toRemove) {
            EmitterRef ref = m.remove(id);
            emitterIndex.remove(id);
            safeComplete(ref == null ? null : ref.emitter);
        }
        if (!toRemove.isEmpty()) {
            log.debug("Cleaned {} broken emitters for user={}", toRemove.size(), username);
        }
    }
    
    private void touch(String user, String id) {
        ConcurrentHashMap<String, EmitterRef> m = registry.get(user);
        if (m != null) {
            EmitterRef ref = m.get(id);
            if (ref != null) {
                ref.touchNow();
            }
        }
    }
    
    private void removeEmitter(String username, String emitterId, SseEmitter emitter) {
        ConcurrentHashMap<String, EmitterRef> m = registry.get(username);
        if (m != null) {
            EmitterRef ref = m.get(emitterId);
            
            // Remove only if mapping still points to this emitter instance
            if (ref != null && ref.emitter == emitter) {
                m.remove(emitterId);
                emitterIndex.remove(emitterId);
                if (m.isEmpty()) {
                    registry.remove(username);
                }
            }
        }
    }
    
    private void safeComplete(SseEmitter emitter) {
        if (emitter == null) {
            return;
        }
        try {
            emitter.complete(); // Graceful close
        } catch (Exception ex) {
            log.warn("Complete emitter failed: {}", ex.getMessage(), ex);
        }
    }
    
    /**
     * Register the emitter for the given user/id, replacing any previous one,
     * and update the reverse index to ensure ownership is correct.
     */
    private void registerEmitter(String user, String id, SseEmitter emitter) {
        ConcurrentHashMap<String, EmitterRef> userMap =
                registry.computeIfAbsent(user, k -> new ConcurrentHashMap<>());
        
        // Replace existing emitter with same id if present
        EmitterRef prev = userMap.put(id, new EmitterRef(id, emitter));
        if (prev != null) {
            safeComplete(prev.emitter);
        }
        
        // Maintain reverse index (move ownership if necessary)
        String prevUser = emitterIndex.put(id, user);
        if (prevUser != null && !prevUser.equals(user)) {
            ConcurrentHashMap<String, EmitterRef> pm = registry.get(prevUser);
            if (pm != null) {
                EmitterRef old = pm.remove(id);
                safeComplete(old == null ? null : old.emitter);
                if (pm.isEmpty()) {
                    registry.remove(prevUser);
                }
            }
        }
    }
    
    /**
     * Attach lifecycle callbacks to auto-remove the emitter on completion/timeout/error.
     */
    private void wireEmitterLifecycle(String user, String id, SseEmitter emitter) {
        emitter.onCompletion(() -> removeEmitter(user, id, emitter));
        emitter.onTimeout(() -> removeEmitter(user, id, emitter));
        emitter.onError(ex -> removeEmitter(user, id, emitter));
    }
    
    /**
     * Send the initial "init" event and mark activity; on failure, remove and throw.
     */
    private void initEmitterOrFail(String user, String id, SseEmitter emitter) {
        try {
            Map<String, Object> init = Map.of("status", "OK", "emitterId", id, "username", user);
            emitter.send(SseEmitter.event().name("init").id(id).data(init));
            touch(user, id);
        } catch (IOException e) {
            removeEmitter(user, id, emitter);
            throw new IllegalStateException("SSE initialization failed for user=" + user, e);
        }
    }
    
    private String resolveEmitterId(String candidate) {
        if (StringUtils.hasText(candidate)) {
            return candidate;
        }
        return UUID.randomUUID().toString();
    }
    
    private SseEmitter newEmitterWithConfig() {
        long timeoutMs = resolveEmitterTimeoutMillis(properties.getEmitterTimeout());
        return new SseEmitter(timeoutMs);
    }
    
    private String resolveHeartbeatEventName() {
        String event = properties.getHeartbeatEventName();
        if (!StringUtils.hasText(event)) {
            return "ping";
        }
        return event;
    }
    
    private long resolveEmitterTimeoutMillis(Duration d) {
        // SseEmitter expects millis; a value of 0 means "no timeout".
        if (d == null || d.isZero() || d.isNegative()) {
            return 0L;
        }
        return d.toMillis();
    }
    
    private String resolveUsername(String candidate) {
        if (StringUtils.hasText(candidate)) {
            return candidate;
        }
        
        // Fallback to security context (may return null depending on auth setup)
        String fromSecurity = CoreUtils.getUsername();
        if (!StringUtils.hasText(fromSecurity)) {
            throw new IllegalStateException("Cannot resolve username for SSE subscription.");
        }
        return Objects.requireNonNull(fromSecurity);
    }
    
    /**
     * Iterate all emitters, apply a visitor to decide removal, and perform cleanup atomically per user.
     *
     * @param visitor decision logic per emitter
     * @return number of removed emitters
     */
    private int scanAndRemove(EmitterVisitor visitor) {
        int totalRemoved = 0;
        
        for (Map.Entry<String, ConcurrentHashMap<String, EmitterRef>> userEntry : registry.entrySet()) {
            String user = userEntry.getKey();
            ConcurrentHashMap<String, EmitterRef> m = userEntry.getValue();
            if (m == null || m.isEmpty()) {
                continue;
            }
            
            List<String> toRemove = new ArrayList<>();
            for (Map.Entry<String, EmitterRef> e : m.entrySet()) {
                String id = e.getKey();
                EmitterRef ref = e.getValue();
                if (visitor.shouldRemove(user, id, ref)) {
                    toRemove.add(id);
                }
            }
            
            totalRemoved += applyRemovals(user, m, toRemove);
        }
        
        return totalRemoved;
    }
    
    /**
     * Remove a batch of emitters from a user's map, update reverse index, and complete them safely.
     *
     * @param user user name
     * @param m    user's emitter map
     * @param ids  ids to remove
     * @return number removed
     */
    private int applyRemovals(String user, ConcurrentHashMap<String, EmitterRef> m, Collection<String> ids) {
        int removed = 0;
        
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        
        for (String id : ids) {
            EmitterRef ref = m.remove(id);
            emitterIndex.remove(id);
            safeComplete(ref == null ? null : ref.emitter);
            removed++;
        }
        
        if (m.isEmpty()) {
            registry.remove(user);
        }
        
        return removed;
    }
    
    /**
     * Functional hook used by {@link #scanAndRemove(EmitterVisitor)} to decide
     * whether an emitter should be removed.
     */
    @FunctionalInterface
    private interface EmitterVisitor {
        /**
         * @param user username owning the emitter
         * @param id   emitter id
         * @param ref  emitter reference
         * @return {@code true} if the emitter should be removed; otherwise {@code false}
         */
        boolean shouldRemove(String user, String id, EmitterRef ref);
    }
    
    private static final class EmitterRef {
        @SuppressWarnings("unused")
        final String id;
        final SseEmitter emitter;
        final AtomicLong lastActivityMs = new AtomicLong();
        
        EmitterRef(String id, SseEmitter emitter) {
            this.id = id;
            this.emitter = emitter;
            this.lastActivityMs.set(System.currentTimeMillis());
        }
        
        void touchNow() {
            this.lastActivityMs.set(System.currentTimeMillis());
        }
    }
    
    // endregion
}
