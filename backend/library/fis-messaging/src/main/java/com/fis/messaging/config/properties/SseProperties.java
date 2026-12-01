package com.fis.messaging.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * @author Phuc Vu Minh
 * @since 10/11/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "messaging.sse")
public class SseProperties {
    
    /**
     * Enable SSE controller/service.
     * Defaults to {@code false}.
     */
    private boolean enabled = false;
    
    /**
     * Per-emitter timeout.
     *
     * <p>{@code Duration.ZERO} means "no timeout" (recommended behind reverse proxies).
     * Implementations should translate to the underlying framework semantics.</p>
     */
    private Duration emitterTimeout = Duration.ZERO;
    
    /**
     * Enable scheduled eviction of idle emitters.
     */
    private boolean idleEvictEnabled = true;
    
    /**
     * Consider an emitter idle if no successful <em>application</em> push
     * (excluding heartbeat unless configured) has happened for this duration.
     * Typical values: {@code 10m} - {@code 30m}, depending on your use case.
     */
    private Duration idleEvictAfter = Duration.ofMinutes(30);
    
    /**
     * How often the scheduler scans for idle emitters.
     */
    private Duration idleCheckInterval = Duration.ofMinutes(1);
    
    /**
     * Enable periodic heartbeat checks to proactively detect broken connections.
     */
    private boolean heartbeatEnabled = false;
    
    /**
     * How often heartbeats are attempted.
     *
     * <p>Only emitters whose last <em>activity</em> is older than this interval
     * will receive a heartbeat in the current scan.</p>
     */
    private Duration heartbeatInterval = Duration.ofMinutes(1);
    
    /**
     * SSE event name used for heartbeats.
     *
     * <p>Defaults to {@code "ping"} if blank.</p>
     */
    private String heartbeatEventName = "ping";
    
    /**
     * Whether a successful heartbeat should be counted as activity and thus
     * reset the idle timer.
     *
     * <p>Defaults to {@code false}: heartbeats prove liveness but do not prevent
     * idle eviction, which is defined as "no app data pushed" for {@code idleEvictAfter}.</p>
     */
    private boolean heartbeatCountsAsActivity = false;
}
