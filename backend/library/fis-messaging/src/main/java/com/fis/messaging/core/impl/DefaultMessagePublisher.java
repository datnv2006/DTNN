package com.fis.messaging.core.impl;

import com.fis.messaging.constants.MessageEngine;
import com.fis.messaging.core.MessagePublisher;
import com.fis.messaging.core.MessagingClientRegistry;
import com.fis.messaging.model.MessageEnvelope;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.lang.Nullable;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.util.Map;

/**
 * Default implementation of {@link MessagePublisher} delegating to engine-specific templates.
 * <p>Methods are intentionally kept small to preserve low cyclomatic complexity.</p>
 *
 * @author Phuc Vu Minh
 * @since 16/09/2025
 */
@Slf4j
public record DefaultMessagePublisher(MessagingClientRegistry registry) implements MessagePublisher {
    
    @Override
    public void publish(MessageEnvelope e) {
        if (e.getEngine() == MessageEngine.KAFKA) {
            if (e.getConnection() == null) {
                publishToKafka(e.getDestination(), e.getKey(), e.getPayload(), e.getHeaders());
            } else {
                publishToKafka(e.getConnection(), e.getDestination(), e.getKey(), e.getPayload(), e.getHeaders());
            }
            return;
        }
        
        String routingKey = e.getKey() != null ? e.getKey() : "";
        if (e.getConnection() == null) {
            publishToRabbit(e.getDestination(), routingKey, e.getPayload(), e.getHeaders());
        } else {
            publishToRabbit(e.getConnection(), e.getDestination(), routingKey, e.getPayload(), e.getHeaders());
        }
    }
    
    @Override
    public void publishToKafka(String topic, String key, Object payload, Map<String, Object> headers) {
        KafkaTemplate<String, Object> kt = registry.kafka();
        sendKafka(kt, topic, key, payload, headers);
    }
    
    @Override
    public void publishToKafka(String connection, String topic, String key, Object payload, Map<String, Object> headers) {
        KafkaTemplate<String, Object> kt = registry.kafka(connection);
        sendKafka(kt, topic, key, payload, headers);
    }
    
    @Override
    public void publishToRabbit(String exchange, String routingKey, Object payload, Map<String, Object> headers) {
        RabbitTemplate rt = registry.rabbit();
        sendRabbit(rt, exchange, routingKey, payload, headers);
    }
    
    @Override
    public void publishToRabbit(String connection, String exchange, String routingKey, Object payload, Map<String, Object> headers) {
        RabbitTemplate rt = registry.rabbit(connection);
        sendRabbit(rt, exchange, routingKey, payload, headers);
    }
    
    // region Internals
    
    /**
     * Send a Kafka record using the provided template.
     *
     * @param kt      Kafka template
     * @param topic   Kafka topic
     * @param key     key
     * @param payload payload to send
     * @param headers optional headers (may be {@code null})
     */
    private void sendKafka(KafkaTemplate<String, Object> kt, String topic, @Nullable String key, Object payload, @Nullable Map<String, Object> headers) {
        if (headers == null || headers.isEmpty()) {
            if (key != null) {
                kt.send(topic, key, payload);
            } else {
                kt.send(topic, payload);
            }
            return;
        }
        
        // Build Message
        MessageBuilder<Object> mb = MessageBuilder.withPayload(payload);
        mb.copyHeaders(headers);
        mb.setHeader(KafkaHeaders.TOPIC, topic);
        
        if (key != null) {
            mb.setHeader(KafkaHeaders.KEY, key);
        }
        
        final Message<Object> message = mb.build();
        
        // Transactional send so headers + payload are committed atomically
        kt.executeInTransaction((KafkaOperations<String, Object> ops) -> {
            ops.send(message);
            return Boolean.TRUE;
        });
    }
    
    /**
     * Send a RabbitMQ message using the provided template.
     *
     * @param rt         Rabbit template
     * @param exchange   exchange name
     * @param routingKey routing key
     * @param payload    payload to send
     * @param headers    optional headers (may be {@code null})
     */
    private void sendRabbit(RabbitTemplate rt, String exchange, String routingKey, Object payload, @Nullable Map<String, Object> headers) {
        if (headers == null || headers.isEmpty()) {
            rt.convertAndSend(exchange, routingKey, payload);
            return;
        }
        MessagePostProcessor withHeaders = msg -> {
            headers.forEach((k, v) -> msg.getMessageProperties().setHeader(k, v));
            return msg;
        };
        rt.convertAndSend(exchange, routingKey, payload, withHeaders);
    }
    
    // endregion
}
