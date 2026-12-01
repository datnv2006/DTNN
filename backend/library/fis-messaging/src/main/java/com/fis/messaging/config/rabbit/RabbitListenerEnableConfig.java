package com.fis.messaging.config.rabbit;

import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/**
 * Enables Rabbit listener infrastructure when explicitly allowed by property.
 * <p>
 * This ensures that {@code @RabbitListener} annotations are processed only
 * if messaging.rabbit-listener-enabled=true.
 *
 * @author Phuc Vu Minh
 * @since 22/09/2025
 */
@EnableRabbit
@AutoConfiguration
@ConditionalOnProperty(prefix = "messaging",
        name = "rabbit-listener-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class RabbitListenerEnableConfig {

}
