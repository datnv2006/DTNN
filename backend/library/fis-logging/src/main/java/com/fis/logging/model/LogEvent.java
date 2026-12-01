package com.fis.logging.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 05/09/2025
 */
@Data
@Builder
@AllArgsConstructor
// @NoArgsConstructor để Jackson deserialize được khi bản tin đi qua Kafka
// (KafkaHttpLogSink -> topic -> HttpLogKafkaListener). @Builder một mình không đủ.
@NoArgsConstructor
public final class LogEvent {
    
    private String requestId;
    private String correlationId;
    private Origin origin;
    
    // App / host identity
    private String appName;
    private String hostName;
    private String hostIp;
    
    // Security / tenancy
    private String username;
    private String tenantId;
    
    // Timing
    private Instant startedAt;
    private Instant endedAt;
    private Long durationMs;
    
    // Request meta
    private String remoteAddr;
    private String method;
    private String scheme;
    private String host;
    private Integer port;
    private String path;
    private String query;
    private String targetService; // For client exchange
    
    // Response meta
    private Integer status;
    
    // Headers (flattened)
    private Map<String, String> requestHeaders;
    private Map<String, String> responseHeaders;
    
    // Bodies
    private String requestBody;
    private String responseBody;
    
    private String error;
    
    public enum Origin {
        SERVER, CLIENT
    }
}
