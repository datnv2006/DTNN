package com.fis.messaging.service;

import org.springframework.lang.Nullable;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * SSE service for user-scoped subscriptions and pushes.
 *
 * @author Phuc Vu Minh
 * @since 10/11/2025
 */
public interface SseService {
    
    /**
     * Open an SSE stream for a username.
     *
     * <p>If {@code username} is {@code null} or blank, the implementation must attempt to resolve it
     * from the security context (e.g., {@code SecurityContextHolder}).</p>
     *
     * @param username nullable username; if blank, resolved from the security context
     * @return a live {@link SseEmitter} bound to the resolved username
     * @throws IllegalStateException if the username cannot be resolved
     */
    SseEmitter subscribe(@Nullable String username);
    
    /**
     * Open an SSE stream for a username with an optional client-provided emitter id.
     *
     * <p>If {@code emitterId} is {@code null} or blank, the implementation should generate a new id.
     * If an emitter with the same {@code emitterId} already exists for the user, it should be
     * gracefully completed and replaced.</p>
     *
     * @param username  nullable username; if blank, resolved from the security context
     * @param emitterId optional client-provided identifier for this emitter
     * @return a live {@link SseEmitter} bound to the resolved username and id
     * @throws IllegalStateException if the username cannot be resolved
     */
    SseEmitter subscribe(@Nullable String username, @Nullable String emitterId);
    
    /**
     * Send a payload to all active emitters of the given username using the default event name.
     *
     * <p>No-op if the username has no active subscribers.</p>
     *
     * @param username target username (must be non-blank)
     * @param payload  any serializable object (handled by Spring's message converters)
     */
    void sendToUser(String username, Object payload);
    
    /**
     * Send a payload with a custom event name to all active emitters of the given username.
     *
     * <p>If {@code eventName} is {@code null} or blank, a sensible default (e.g., {@code "message"})
     * must be used. No-op if the username has no active subscribers.</p>
     *
     * @param username  target username (must be non-blank)
     * @param eventName SSE event name; if {@code null} or blank, the default name is used
     * @param payload   any serializable object (handled by Spring's message converters)
     */
    void sendToUser(String username, @Nullable String eventName, Object payload);
    
    /**
     * Get the number of active emitters for a username.
     *
     * @param username username (non-blank)
     * @return the count of active emitters associated with that user
     */
    int activeEmitters(String username);
    
    /**
     * Check whether a username currently has any active SSE subscribers.
     *
     * <p>Implementations may treat a {@code null} or blank username as having no subscribers.</p>
     *
     * @param username username to check (nullable)
     * @return {@code true} if at least one active emitter exists; {@code false} otherwise
     */
    boolean hasSubscriber(@Nullable String username);
    
    /**
     * Close and remove all active emitters bound to the resolved username.
     *
     * <p>If {@code username} is {@code null} or blank, the implementation must resolve it
     * from the security context. No-op if there are no active emitters.</p>
     *
     * @param username nullable username; if blank, resolved from the security context
     * @throws IllegalStateException if the username cannot be resolved
     */
    void unsubscribe(@Nullable String username);
    
    /**
     * Close and remove exactly one SSE emitter identified by {@code emitterId}.
     *
     * <p><strong>Emitter id takes precedence:</strong> the implementation must first resolve
     * the username from its internal {@code emitterId -> username} index and use that mapping
     * even if a different username is provided. If the id is unknown, the implementation may
     * fall back to the provided {@code username} (if any). This method is a no-op if the
     * emitter cannot be found.</p>
     *
     * @param username  optional username hint; used only as a fallback when id lookup fails
     * @param emitterId required emitter identifier
     * @return {@code true} if an emitter was found and removed; {@code false} otherwise
     */
    boolean unsubscribeById(@Nullable String username, String emitterId);
}
