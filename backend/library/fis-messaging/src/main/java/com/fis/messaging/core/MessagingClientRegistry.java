package com.fis.messaging.core;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Registry resolving messaging clients (Kafka/Rabbit) by default or by name.
 *
 * @author Phuc Vu Minh
 * @since 16/09/2025
 */
public interface MessagingClientRegistry {
    
    /**
     * Resolve the default {@link KafkaTemplate}.
     *
     * @return default Kafka template
     * @throws IllegalStateException if no Kafka connection is configured
     */
    KafkaTemplate<String, Object> kafka();
    
    /**
     * Resolve a named {@link KafkaTemplate}.
     *
     * @param name logical connection name
     * @return Kafka template bound to the given connection
     * @throws IllegalArgumentException if the name is not found
     */
    KafkaTemplate<String, Object> kafka(String name);
    
    /**
     * Resolve the default {@link RabbitTemplate}.
     *
     * @return default Rabbit template
     * @throws IllegalStateException if no Rabbit connection is configured
     */
    RabbitTemplate rabbit();
    
    /**
     * Resolve a named {@link RabbitTemplate}.
     *
     * @param name logical connection name
     * @return Rabbit template bound to the given connection
     * @throws IllegalArgumentException if the name is not found
     */
    RabbitTemplate rabbit(String name);
}
