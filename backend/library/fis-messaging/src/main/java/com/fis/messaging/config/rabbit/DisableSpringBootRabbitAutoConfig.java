package com.fis.messaging.config.rabbit;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * @author Phuc Vu Minh
 * @since 14/09/2025
 */
@Configuration
@EnableAutoConfiguration(exclude = RabbitAutoConfiguration.class)
@ConditionalOnProperty(prefix = "messaging", name = "disable-rabbit-auto-config", havingValue = "true", matchIfMissing = true)
public class DisableSpringBootRabbitAutoConfig {

}
