package com.fis.messaging.model;

import com.fis.messaging.constants.MessageEngine;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.lang.Nullable;

import java.util.Map;

/**
 * Cross-engine message wrapper for {@link com.fis.messaging.core.MessagePublisher}.
 * <p>Semantics:</p>
 * <ul>
 *   <li>{@code engine}: target engine (Kafka or Rabbit).</li>
 *   <li>{@code connection}: logical connection name; {@code null} selects the engine default.</li>
 *   <li>{@code destination}: Kafka topic or Rabbit exchange.</li>
 *   <li>{@code key}: Kafka message key or Rabbit routing key; may be {@code null} for Kafka.</li>
 *   <li>{@code payload}: message body.</li>
 *   <li>{@code headers}: optional headers.</li>
 * </ul>
 *
 * @author Phuc Vu Minh
 * @since 15/09/2025
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageEnvelope {
    
    /**
     * Target engine (Kafka or Rabbit).
     */
    private MessageEngine engine;
    
    /**
     * Logical connection name.
     * {@code null} selects the engine default.
     */
    @Nullable
    private String connection;
    
    /**
     * Kafka topic or Rabbit exchange.
     */
    private String destination;
    
    /**
     * Kafka message key or Rabbit routing key.
     * May be {@code null} for Kafka.
     */
    @Nullable
    private String key;
    
    /**
     * Message body payload.
     */
    private Object payload;
    
    /**
     * Optional headers.
     */
    @Nullable
    private Map<String, Object> headers;
}
