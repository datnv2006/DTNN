package com.fis.messaging.core;

import com.fis.messaging.model.MessageEnvelope;
import org.springframework.lang.Nullable;

import java.util.Map;

/**
 * Facade for publishing messages to Kafka or RabbitMQ.
 *
 * @author Phuc Vu Minh
 * @since 15/09/2025
 */
public interface MessagePublisher {
    
    /**
     * Publish a message described by a {@link MessageEnvelope}.
     *
     * @param envelope message descriptor (engine, connection, destination, key/routing, etc.)
     * @throws IllegalStateException if the target engine has no configured connection
     */
    void publish(MessageEnvelope envelope);
    
    /**
     * Publish to the default Kafka connection.
     *
     * @param topic   Kafka topic
     * @param key     optional Kafka key (may be {@code null})
     * @param payload message payload
     * @param headers optional headers (may be {@code null})
     */
    void publishToKafka(String topic, @Nullable String key, Object payload, @Nullable Map<String, Object> headers);
    
    /**
     * Publish to a named Kafka connection.
     *
     * @param connection Kafka connection name
     * @param topic      Kafka topic
     * @param key        optional Kafka key (may be {@code null})
     * @param payload    message payload
     * @param headers    optional headers (may be {@code null})
     */
    void publishToKafka(String connection, String topic, @Nullable String key, Object payload, @Nullable Map<String, Object> headers);
    
    /**
     * Publish to the default Rabbit connection.
     *
     * @param exchange   Rabbit exchange
     * @param routingKey Rabbit routing key
     * @param payload    message payload
     * @param headers    optional headers (may be {@code null})
     */
    void publishToRabbit(String exchange, String routingKey, Object payload, @Nullable Map<String, Object> headers);
    
    /**
     * Publish to a named Rabbit connection.
     *
     * @param connection Rabbit connection name
     * @param exchange   Rabbit exchange
     * @param routingKey Rabbit routing key
     * @param payload    message payload
     * @param headers    optional headers (may be {@code null})
     */
    void publishToRabbit(String connection, String exchange, String routingKey, Object payload, @Nullable Map<String, Object> headers);
}
