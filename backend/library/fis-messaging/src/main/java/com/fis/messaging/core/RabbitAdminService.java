package com.fis.messaging.core;

import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Binding;

import java.util.Map;

/**
 * Runtime Rabbit management using {@link AmqpAdmin}.
 * Provides declare/delete/purge & (un)bind helpers with convenient overloads.
 *
 * @author Phuc Vu Minh
 * @since 22/09/2025
 */
public interface RabbitAdminService {
    
    /**
     * Supported exchange types.
     */
    enum ExchangeType {
        DIRECT, TOPIC, FANOUT, HEADERS
    }
    
    // region AdminClient Access
    
    /**
     * Resolve {@link AmqpAdmin} by connection id (null/blank => default).
     *
     * @throws IllegalStateException if no admins available
     */
    AmqpAdmin getAdmin(String connectionId);
    
    // endregion
    
    // region Exchange
    
    /**
     * Exchange properties to declare.
     *
     * @param name       exchange name (required)
     * @param type       exchange type enum (required)
     * @param durable    durable flag
     * @param autoDelete auto-delete flag
     * @param internal   internal flag
     * @param arguments  additional arguments (nullable)
     */
    record ExchangeSpec(String name,
                        ExchangeType type,
                        boolean durable,
                        boolean autoDelete,
                        boolean internal,
                        Map<String, Object> arguments) {
    }
    
    /**
     * Declare an exchange (idempotent). When {@code recreateOnMismatch} is {@code true} and the exchange
     * exists with different properties, the method attempts to delete and re-declare it.
     *
     * @param connectionId       logical connection id (nullable)
     * @param exchange           exchange properties (required)
     * @param recreateOnMismatch delete & re-declare when "inequivalent arg" is detected
     */
    void declareExchange(String connectionId, ExchangeSpec exchange, boolean recreateOnMismatch);
    
    /**
     * Convenience: declare a durable, non-auto-delete, non-internal exchange.
     */
    default void declareExchange(String name, ExchangeType type) {
        declareExchange(null, new ExchangeSpec(name, type, true, false, false, null), false);
    }
    
    /**
     * Delete an exchange (idempotent).
     *
     * @param connectionId logical connection id (nullable)
     * @param name         exchange name
     */
    void deleteExchange(String connectionId, String name);
    
    /**
     * Delete an exchange.
     */
    default void deleteExchange(String name) {
        deleteExchange(null, name);
    }
    
    // endregion
    
    // region Queue
    
    /**
     * Queue properties to declare.
     *
     * @param name       queue name
     * @param durable    durable flag
     * @param exclusive  exclusive flag
     * @param autoDelete auto-delete flag
     * @param arguments  additional arguments (nullable)
     */
    record QueueSpec(String name,
                     boolean durable,
                     boolean exclusive,
                     boolean autoDelete,
                     Map<String, Object> arguments) {
    }
    
    /**
     * Declare a queue.
     * <p>
     * Default behavior is idempotent: if the queue already exists, nothing is changed.
     * To "update" properties, set {@code recreateOnMismatch = true}. RabbitMQ does not allow
     * in-place modification; the queue must be deleted and re-declared (preferably when unused/empty).
     * </p>
     *
     * @param connectionId       logical connection id (nullable)
     * @param queue              queue properties
     * @param recreateOnMismatch delete & re-declare when "inequivalent arg" is detected
     * @param deleteUnusedOnly   only delete when unused (recommended true for safety)
     * @param deleteEmptyOnly    only delete when empty (recommended true for safety)
     */
    void declareQueue(String connectionId,
                      QueueSpec queue,
                      boolean recreateOnMismatch,
                      boolean deleteUnusedOnly,
                      boolean deleteEmptyOnly);
    
    /**
     * Convenience: declare a durable, non-exclusive, non-auto-delete queue.
     */
    default void declareQueue(String name) {
        declareQueue(null, new QueueSpec(name, true, false, false, null), false, true, true);
    }
    
    /**
     * Delete a queue (idempotent).
     *
     * @param connectionId logical connection id (nullable)
     * @param name         queue name
     * @param unusedOnly   only delete when unused
     * @param emptyOnly    only delete when empty
     */
    void deleteQueue(String connectionId, String name, boolean unusedOnly, boolean emptyOnly);
    
    /**
     * Delete a queue.
     */
    default void deleteQueue(String name) {
        deleteQueue(null, name, false, false);
    }
    
    /**
     * Purge all messages in a queue (idempotent).
     *
     * @param connectionId logical connection id (nullable)
     * @param name         queue name
     * @param noWait       whether to return immediately without waiting for completion
     */
    void purgeQueue(String connectionId, String name, boolean noWait);
    
    /**
     * Purge all messages in a queue.
     */
    default void purgeQueue(String name) {
        purgeQueue(null, name, true);
    }
    
    // endregion
    
    // region Binding
    
    /**
     * Bind a queue to an exchange.
     *
     * @param connectionId logical connection id (nullable)
     * @param queue        destination queue
     * @param exchange     source exchange
     * @param routingKey   routing key (empty for fanout/headings-only)
     * @param arguments    extra bind arguments (nullable)
     */
    void bindQueue(String connectionId,
                   String queue,
                   String exchange,
                   String routingKey,
                   Map<String, Object> arguments);
    
    /**
     * Bind a queue to an exchange.
     */
    default void bindQueue(String queue, String exchange) {
        bindQueue(null, queue, exchange, "", null);
    }
    
    /**
     * Bind a queue to an exchange.
     */
    default void bindQueue(String queue, String exchange, String routingKey) {
        bindQueue(null, queue, exchange, routingKey, null);
    }
    
    /**
     * Unbind a queue from an exchange.
     *
     * @param connectionId logical connection id (nullable)
     * @param queue        destination queue
     * @param exchange     source exchange
     * @param routingKey   routing key used when binding
     * @param arguments    bind arguments (nullable)
     */
    void unbindQueue(String connectionId,
                     String queue,
                     String exchange,
                     String routingKey,
                     Map<String, Object> arguments);
    
    /**
     * Unbind a queue from an exchange.
     */
    default void unbindQueue(String queue, String exchange) {
        unbindQueue(null, queue, exchange, "", null);
    }
    
    /**
     * Declare a custom {@link Binding} instance (advanced scenarios).
     *
     * @param connectionId logical connection id (nullable)
     * @param binding      binding instance to declare
     */
    void declareBinding(String connectionId, Binding binding);
    
    /**
     * Declare a custom {@link Binding} instance.
     */
    default void declareBinding(Binding binding) {
        declareBinding(null, binding);
    }
    
    // endregion
}
