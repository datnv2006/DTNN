package com.fis.core.config.properties;

import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * @author Phuc Vu Minh
 * @since 18/08/2025
 */
@Data
@Validated
@Configuration
@ConfigurationProperties(prefix = "http.client")
public class HttpClientProperties {
    
    /**
     * Turn on/off Apache HttpClient beans.
     */
    private boolean enabled = true;
    
    /**
     * Max pooled connections across all routes.
     */
    @Min(1)
    private int maxTotal = 200;
    
    /**
     * Max pooled connections per route (host).
     */
    @Min(1)
    private int maxPerRoute = 50;
    
    /**
     * Default keep-alive when server does not send 'Keep-Alive: timeout=..'.
     */
    @Min(1)
    private long defaultKeepAliveSeconds = 30;
    
    /**
     * Connect timeout (TCP handshake).
     */
    private Duration connectTimeout = Duration.ofSeconds(5);
    
    /**
     * Time to wait for a connection from the pool.
     */
    private Duration connectionRequestTimeout = Duration.ofSeconds(5);
    
    /**
     * Read/response timeout.
     */
    private Duration responseTimeout = Duration.ofSeconds(30);
    
    /**
     * Validate pooled connections after being idle for this duration.
     */
    private Duration validateAfter = Duration.ofSeconds(5);
    
    /**
     * Auto-evict connections idle longer than this duration (0 disables).
     */
    private Duration evictIdle = Duration.ofSeconds(60);
    
    /**
     * Enable scheduled idle monitor (usually not needed if evict* is on).
     */
    private boolean idleMonitorEnabled = false;
    
    /**
     * Idle monitor tick interval.
     */
    private Duration idleMonitorInterval = Duration.ofSeconds(30);
    
    /**
     * Bypass SSL validation (trust-all + disable hostname verification).
     */
    private boolean insecure = false;
}
