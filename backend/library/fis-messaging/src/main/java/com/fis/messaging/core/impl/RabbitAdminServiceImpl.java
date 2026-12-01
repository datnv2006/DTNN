package com.fis.messaging.core.impl;

import com.fis.messaging.config.properties.MessagingProperties;
import com.fis.messaging.constants.RabbitBeanNames;
import com.fis.messaging.core.RabbitAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.Map;

/**
 * Default implementation of {@link RabbitAdminService} using {@link AmqpAdmin}.
 *
 * @author Phuc Vu Minh
 * @since 23/09/2025
 */
@Service
@RequiredArgsConstructor
public class RabbitAdminServiceImpl implements RabbitAdminService {
    
    private final MessagingProperties properties;
    
    @Qualifier(RabbitBeanNames.RABBIT_ADMINS)
    private final Map<String, AmqpAdmin> admins;
    
    // region AdminClient Access
    
    @Override
    public AmqpAdmin getAdmin(String connectionId) {
        if (StringUtils.hasText(connectionId)) {
            AmqpAdmin a = admins.get(connectionId);
            if (a != null) {
                return a;
            }
        }
        String def = properties.getRabbitDefault();
        if (StringUtils.hasText(def)) {
            AmqpAdmin a = admins.get(def);
            if (a != null) {
                return a;
            }
        }
        if (!admins.isEmpty()) {
            return admins.values().iterator().next();
        }
        throw new IllegalStateException("No Rabbit AmqpAdmin beans are available.");
    }
    
    // endregion
    
    // region Exchange
    
    @Override
    public void declareExchange(String connectionId, ExchangeSpec spec, boolean recreateOnMismatch) {
        AmqpAdmin admin = getAdmin(connectionId);
        Exchange exchange = buildExchange(spec.name(), spec.type(), spec.durable(), spec.autoDelete(), spec.internal(),
                spec.arguments());
        try {
            admin.declareExchange(exchange);
        } catch (AmqpException ex) {
            if (recreateOnMismatch && isInequivalentArgs(ex)) {
                // Best-effort "upsert": delete then declare again
                safeDeleteExchange(admin, spec.name());
                admin.declareExchange(exchange);
            } else {
                throw ex;
            }
        }
    }
    
    @Override
    public void deleteExchange(String connectionId, String name) {
        getAdmin(connectionId).deleteExchange(name);
    }
    
    // endregion
    
    // region Queue
    
    @Override
    public void declareQueue(String connectionId,
                             QueueSpec spec,
                             boolean recreateOnMismatch,
                             boolean deleteUnusedOnly,
                             boolean deleteEmptyOnly) {
        AmqpAdmin admin = getAdmin(connectionId);
        
        // Passive check to avoid PRECONDITION_FAILED when queue already exists.
        if (queueExists(admin, spec.name())) {
            return; // Idempotent: nothing to do
        }
        
        Queue queue = new Queue(spec.name(), spec.durable(), spec.exclusive(), spec.autoDelete(),
                CollectionUtils.isEmpty(spec.arguments()) ? null : spec.arguments());
        try {
            admin.declareQueue(queue);
        } catch (AmqpException ex) {
            if (recreateOnMismatch && isInequivalentArgs(ex)) {
                // Safer recreate: only when unused/empty (caller controls flags)
                admin.deleteQueue(spec.name(), deleteUnusedOnly, deleteEmptyOnly);
                admin.declareQueue(queue);
            } else {
                throw ex;
            }
        }
    }
    
    @Override
    public void deleteQueue(String connectionId, String name, boolean unusedOnly, boolean emptyOnly) {
        getAdmin(connectionId).deleteQueue(name, unusedOnly, emptyOnly);
    }
    
    @Override
    public void purgeQueue(String connectionId, String name, boolean noWait) {
        getAdmin(connectionId).purgeQueue(name, noWait);
    }
    
    // endregion
    
    // region Binding
    
    @Override
    public void bindQueue(String connectionId,
                          String queue,
                          String exchange,
                          String routingKey,
                          Map<String, Object> arguments) {
        Binding b = new Binding(queue,
                Binding.DestinationType.QUEUE,
                exchange,
                routingKey == null ? "" : routingKey,
                CollectionUtils.isEmpty(arguments) ? null : arguments);
        getAdmin(connectionId).declareBinding(b);
    }
    
    @Override
    public void unbindQueue(String connectionId,
                            String queue,
                            String exchange,
                            String routingKey,
                            Map<String, Object> arguments) {
        Binding b = new Binding(queue,
                Binding.DestinationType.QUEUE,
                exchange,
                routingKey == null ? "" : routingKey,
                CollectionUtils.isEmpty(arguments) ? null : arguments);
        getAdmin(connectionId).removeBinding(b);
    }
    
    @Override
    public void declareBinding(String connectionId, Binding binding) {
        getAdmin(connectionId).declareBinding(binding);
    }
    
    // endregion
    
    // region Internals
    
    /**
     * Build an {@link Exchange} from properties.
     */
    private Exchange buildExchange(String name,
                                   ExchangeType type,
                                   boolean durable,
                                   boolean autoDelete,
                                   boolean internal,
                                   Map<String, Object> arguments) {
        ExchangeBuilder base = switch (type) {
            case DIRECT -> ExchangeBuilder.directExchange(name);
            case TOPIC -> ExchangeBuilder.topicExchange(name);
            case FANOUT -> ExchangeBuilder.fanoutExchange(name);
            case HEADERS -> ExchangeBuilder.headersExchange(name);
        };
        
        ExchangeBuilder b = base.durable(durable);
        if (autoDelete) {
            b = b.autoDelete();
        }
        if (internal) {
            b = b.internal();
        }
        if (!CollectionUtils.isEmpty(arguments)) {
            b = b.withArguments(arguments);
        }
        return b.build();
    }
    
    /**
     * Passive queue existence probe via {@link AmqpAdmin#getQueueProperties(String)}.
     */
    private boolean queueExists(AmqpAdmin admin, String name) {
        try {
            return admin.getQueueProperties(name) != null;
        } catch (Exception ignore) {
            return false;
        }
    }
    
    /**
     * Best-effort delete exchange; swallow errors to keep upsert flow simple.
     */
    private void safeDeleteExchange(AmqpAdmin admin, String name) {
        try {
            admin.deleteExchange(name);
        } catch (Exception ignore) {
            // Ignore
        }
    }
    
    /**
     * Detects RabbitMQ PRECONDITION_FAILED due to "inequivalent arg" across nested causes.
     */
    private boolean isInequivalentArgs(Throwable t) {
        while (t != null) {
            String msg = t.getMessage();
            if (msg != null && msg.contains("inequivalent arg")) {
                return true;
            }
            t = t.getCause();
        }
        return false;
    }
    
    // endregion
}
