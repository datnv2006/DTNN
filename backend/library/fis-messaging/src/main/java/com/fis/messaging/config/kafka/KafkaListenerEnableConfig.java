package com.fis.messaging.config.kafka;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.EnableKafka;

/**
 * Enables Kafka listener infrastructure when explicitly allowed by property.
 * <p>
 * This ensures that {@code @KafkaListener} annotations are processed only
 * if messaging.kafka-listener-enabled=true.
 *
 * @author Phuc Vu Minh
 * @since 18/09/2025
 */
@EnableKafka
@AutoConfiguration
@ConditionalOnProperty(prefix = "messaging",
        name = "kafka-listener-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class KafkaListenerEnableConfig {

}
