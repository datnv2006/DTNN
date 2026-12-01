package com.fis.logging.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 13/11/2025
 */
@Data
@Builder
@AllArgsConstructor
// @NoArgsConstructor để Jackson deserialize được khi bản tin đi qua Kafka
// (KafkaHttpLogSink -> topic -> HttpLogKafkaListener). @Builder một mình không đủ.
@NoArgsConstructor
public class HttpLogMessage {
    
    /**
     * Correlation id provided by Logbook.
     */
    private String correlationId;
    
    /**
     * Lifecycle phase.
     */
    private Phase phase;
    
    /**
     * Event payload snapshot.
     */
    private LogEvent payload;
    
    /**
     * Lifecycle phase of the HTTP exchange.
     */
    public enum Phase {
        REQUEST,
        RESPONSE
    }
}
