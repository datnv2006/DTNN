package com.fis.messaging.core.impl;

import com.fis.messaging.core.MessagingClientRegistry;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.Map;
import java.util.Objects;

/**
 * In-memory implementation of {@link MessagingClientRegistry}.
 * <p>Defaults resolve to the preferred connection when available, or the first entry.</p>
 *
 * @author Phuc Vu Minh
 * @since 16/09/2025
 */
public record DefaultMessagingClientRegistry(
        Map<String, KafkaTemplate<String, Object>> kafkaMap,
        Map<String, RabbitTemplate> rabbitMap,
        String kafkaDefaultName,
        String rabbitDefaultName) implements MessagingClientRegistry {
    
    @Override
    public KafkaTemplate<String, Object> kafka() {
        if (kafkaDefaultName != null && kafkaMap.containsKey(kafkaDefaultName)) {
            return kafkaMap.get(kafkaDefaultName);
        }
        if (!kafkaMap.isEmpty()) {
            return kafkaMap.values().iterator().next();
        }
        throw new IllegalStateException("No Kafka connections configured");
    }
    
    @Override
    public KafkaTemplate<String, Object> kafka(String name) {
        KafkaTemplate<String, Object> t = kafkaMap.get(Objects.requireNonNull(name, "name"));
        if (t == null) {
            throw new IllegalArgumentException("Kafka connection not found: " + name);
        }
        return t;
    }
    
    @Override
    public RabbitTemplate rabbit() {
        if (rabbitDefaultName != null && rabbitMap.containsKey(rabbitDefaultName)) {
            return rabbitMap.get(rabbitDefaultName);
        }
        if (!rabbitMap.isEmpty()) {
            return rabbitMap.values().iterator().next();
        }
        throw new IllegalStateException("No Rabbit connections configured");
    }
    
    @Override
    public RabbitTemplate rabbit(String name) {
        RabbitTemplate t = rabbitMap.get(Objects.requireNonNull(name, "name"));
        if (t == null) {
            throw new IllegalArgumentException("Rabbit connection not found: " + name);
        }
        return t;
    }
}
