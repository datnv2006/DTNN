package com.fis.messaging.config.kafka;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.context.annotation.Configuration;

/**
 * @author Phuc Vu Minh
 * @since 14/09/2025
 */
@Configuration
@EnableAutoConfiguration(exclude = KafkaAutoConfiguration.class)
@ConditionalOnProperty(prefix = "messaging", name = "disable-kafka-auto-config", havingValue = "true", matchIfMissing = true)
public class DisableSpringBootKafkaAutoConfig {

}
