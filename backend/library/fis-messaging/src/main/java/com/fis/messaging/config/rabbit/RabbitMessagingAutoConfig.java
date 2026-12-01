package com.fis.messaging.config.rabbit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.core.util.ApplicationContextUtils;
import com.fis.messaging.config.properties.MessagingProperties;
import com.fis.messaging.constants.RabbitBeanNames;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.event.EventListener;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Auto-configuration for RabbitMQ connections, templates and listener container factories.
 *
 * @author Phuc Vu Minh
 * @since 18/09/2025
 */
@Slf4j
@AutoConfiguration
@RequiredArgsConstructor
@ConditionalOnClass({RabbitTemplate.class, CachingConnectionFactory.class})
public class RabbitMessagingAutoConfig {
    
    private final MessagingProperties properties;
    
    /**
     * Build Rabbit {@link ConnectionFactory} instances for all configured connections.
     */
    @Bean(RabbitBeanNames.RABBIT_CONNECTION_FACTORIES)
    public Map<String, ConnectionFactory> rabbitConnectionFactories() {
        Map<String, ConnectionFactory> factories = new LinkedHashMap<>();
        for (Map.Entry<String, MessagingProperties.Rabbit> e : properties.getRabbit().entrySet()) {
            String id = e.getKey();
            factories.put(id, createConnectionFactory(id, e.getValue()));
        }
        
        return factories;
    }
    
    /**
     * Exposes the default {@link ConnectionFactory} chosen from the built factories.
     */
    @Primary
    @Bean(RabbitBeanNames.DEFAULT_RABBIT_CONNECTION_FACTORY)
    public ConnectionFactory rabbitConnectionFactory(
            @Qualifier(RabbitBeanNames.RABBIT_CONNECTION_FACTORIES) Map<String, ConnectionFactory> factories) {
        return resolveDefault(factories);
    }
    
    /**
     * Build a {@link Jackson2JsonMessageConverter} using an optional shared ObjectMapper if available.
     */
    @Bean
    public Jackson2JsonMessageConverter rabbitMessageConverter(ObjectProvider<ObjectMapper> omProvider) {
        ObjectMapper om = omProvider.getIfAvailable();
        if (om != null) {
            return new Jackson2JsonMessageConverter(om);
        }
        return new Jackson2JsonMessageConverter();
    }
    
    /**
     * Build {@link RabbitTemplate}s for all configured Rabbit connections.
     *
     * @param factories connection factories
     * @param converter jackson converter
     * @return map of Rabbit templates keyed by connection name
     */
    @Bean(RabbitBeanNames.RABBIT_TEMPLATES)
    public Map<String, RabbitTemplate> rabbitTemplates(
            @Qualifier(RabbitBeanNames.RABBIT_CONNECTION_FACTORIES) Map<String, ConnectionFactory> factories,
            Jackson2JsonMessageConverter converter) {
        Map<String, RabbitTemplate> templates = new LinkedHashMap<>();
        for (Map.Entry<String, ConnectionFactory> e : factories.entrySet()) {
            RabbitTemplate rt = new RabbitTemplate(e.getValue());
            rt.setMessageConverter(converter);
            rt.setConfirmCallback((CorrelationData data, boolean ack, String cause) -> {
                if (!ack) {
                    org.slf4j.LoggerFactory.getLogger(RabbitMessagingAutoConfig.class)
                            .error("Rabbit publish not acked: id={}, cause={}", data != null ? data.getId() : "null", cause);
                }
            });
            rt.setReturnsCallback(returned -> org.slf4j.LoggerFactory.getLogger(RabbitMessagingAutoConfig.class)
                    .error("Rabbit returned: exch={}, key={}, replyCode={}, replyText={}",
                            returned.getExchange(), returned.getRoutingKey(),
                            returned.getReplyCode(), returned.getReplyText()));
            templates.put(e.getKey(), rt);
        }
        
        return templates;
    }
    
    
    /**
     * Exposes the default {@link RabbitTemplate} chosen from the built templates.
     */
    @Primary
    @Bean(RabbitBeanNames.DEFAULT_RABBIT_TEMPLATE)
    public RabbitTemplate rabbitTemplate(
            @Qualifier(RabbitBeanNames.RABBIT_TEMPLATES) Map<String, RabbitTemplate> templates) {
        return resolveDefault(templates);
    }
    
    /**
     * Build {@link SimpleRabbitListenerContainerFactory} per connection.
     *
     * @param factories connection factories
     * @param converter jackson converter
     * @return map of listener container factories keyed by connection name
     */
    @Bean(RabbitBeanNames.RABBIT_LISTENER_CONTAINER_FACTORIES)
    public Map<String, SimpleRabbitListenerContainerFactory> rabbitListenerContainerFactories(
            @Qualifier(RabbitBeanNames.RABBIT_CONNECTION_FACTORIES) Map<String, ConnectionFactory> factories,
            Jackson2JsonMessageConverter converter) {
        Map<String, SimpleRabbitListenerContainerFactory> containerFactories = new LinkedHashMap<>();
        for (Map.Entry<String, ConnectionFactory> e : factories.entrySet()) {
            SimpleRabbitListenerContainerFactory f = new SimpleRabbitListenerContainerFactory();
            f.setConnectionFactory(e.getValue());
            f.setMessageConverter(converter);
            containerFactories.put(e.getKey(), f);
        }
        
        return containerFactories;
    }
    
    /**
     * Exposes the default {@link SimpleRabbitListenerContainerFactory} chosen from the built factories.
     */
    @Primary
    @Bean(RabbitBeanNames.DEFAULT_RABBIT_LISTENER_CONTAINER_FACTORY)
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            @Qualifier(RabbitBeanNames.RABBIT_LISTENER_CONTAINER_FACTORIES)
            Map<String, SimpleRabbitListenerContainerFactory> factories) {
        return resolveDefault(factories);
    }
    
    /**
     * Create a map of {@link AmqpAdmin} beans for each RabbitMQ connection factory.
     */
    @Bean(RabbitBeanNames.RABBIT_ADMINS)
    public Map<String, AmqpAdmin> rabbitAdmins(
            @Qualifier(RabbitBeanNames.RABBIT_CONNECTION_FACTORIES) Map<String, ConnectionFactory> factories) {
        Map<String, AmqpAdmin> admins = new LinkedHashMap<>();
        for (Map.Entry<String, ConnectionFactory> e : factories.entrySet()) {
            RabbitAdmin admin = new RabbitAdmin(e.getValue());
            admin.setAutoStartup(true);
            admins.put(e.getKey(), admin);
            log.info("Created RabbitAdmin [{}]", e.getKey());
        }
        return admins;
    }
    
    /**
     * Provide the primary {@link AmqpAdmin} bean.
     */
    @Primary
    @Bean(RabbitBeanNames.DEFAULT_RABBIT_ADMIN)
    public AmqpAdmin rabbitAdmin(@Qualifier(RabbitBeanNames.RABBIT_ADMINS) Map<String, AmqpAdmin> admins) {
        return resolveDefault(admins);
    }
    
    /**
     * Declare RabbitMQ resources (queues, exchanges, bindings) on application startup.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void declareRabbitResourcesOnStartup() {
        if (CollectionUtils.isEmpty(properties.getRabbit())) {
            return;
        }
        for (Map.Entry<String, MessagingProperties.Rabbit> e : properties.getRabbit().entrySet()) {
            declareIfEnabled(e.getKey(), e.getValue());
        }
    }

    private void declareIfEnabled(String id, MessagingProperties.Rabbit cfg) {
        if (!cfg.isCreateOnStartup()) {
            return;
        }
        AmqpAdmin admin = resolveAmqpAdmin(id);
        if (admin == null) {
            log.warn("Rabbit[{}]: AmqpAdmin not found, skip declare.", id);
            return;
        }
        declareAllForConnection(id, cfg, admin);
    }

    // region Internals
    
    private void declareAllForConnection(String id, MessagingProperties.Rabbit cfg, AmqpAdmin admin) {
        declareExchanges(id, cfg, admin);
        declareQueues(id, cfg, admin);
        declareBindings(id, cfg, admin);
    }
    
    private void declareExchanges(String id, MessagingProperties.Rabbit cfg, AmqpAdmin admin) {
        if (CollectionUtils.isEmpty(cfg.getExchanges())) {
            return;
        }
        int n = 0;
        for (Map.Entry<String, MessagingProperties.Rabbit.Exchange> e : cfg.getExchanges().entrySet()) {
            String name = e.getKey();
            MessagingProperties.Rabbit.Exchange x = e.getValue();
            if (x == null) {
                continue;
            }
            x.validate(name);
            Exchange ex = buildExchange(name, x);
            admin.declareExchange(ex);
            n++;
        }
        log.info("Rabbit[{}]: declared {} exchange(s).", id, n);
    }
    
    private void declareQueues(String id, MessagingProperties.Rabbit cfg, AmqpAdmin admin) {
        if (CollectionUtils.isEmpty(cfg.getQueues())) {
            return;
        }
        int n = 0;
        for (Map.Entry<String, MessagingProperties.Rabbit.Queue> e : cfg.getQueues().entrySet()) {
            String name = e.getKey();
            MessagingProperties.Rabbit.Queue q = e.getValue();
            if (q == null) {
                continue;
            }
            
            Queue queue = new Queue(name, q.isDurable(), q.isExclusive(), q.isAutoDelete(), q.getArguments());
            admin.declareQueue(queue);
            n++;
        }
        log.info("Rabbit[{}]: declared {} queue(s).", id, n);
    }
    
    private void declareBindings(String id, MessagingProperties.Rabbit cfg, AmqpAdmin admin) {
        if (CollectionUtils.isEmpty(cfg.getBindings())) {
            return;
        }
        int n = 0;
        for (MessagingProperties.Rabbit.Binding b : cfg.getBindings().values()) {
            if (b == null || !StringUtils.hasText(b.getExchange()) || !StringUtils.hasText(b.getQueue())) {
                continue;
            }
            Binding binding = new Binding(
                    b.getQueue(),
                    Binding.DestinationType.QUEUE,
                    b.getExchange(),
                    b.getRoutingKey() == null ? "" : b.getRoutingKey(),
                    b.getArguments()
            );
            admin.declareBinding(binding);
            n++;
        }
        log.info("Rabbit[{}]: declared {} binding(s).", id, n);
    }
    
    private Exchange buildExchange(String name, MessagingProperties.Rabbit.Exchange x) {
        ExchangeBuilder b = switch (x.getType()) {
            case DIRECT -> ExchangeBuilder.directExchange(name);
            case TOPIC -> ExchangeBuilder.topicExchange(name);
            case FANOUT -> ExchangeBuilder.fanoutExchange(name);
            case HEADERS -> ExchangeBuilder.headersExchange(name);
        };
        
        b = b.durable(x.isDurable());
        if (x.isAutoDelete()) {
            b = b.autoDelete();
        }
        
        if (x.isInternal()) {
            b = b.internal();
        }
        
        if (!CollectionUtils.isEmpty(x.getArguments())) {
            b = b.withArguments(x.getArguments());
        }
        
        return b.build();
    }
    
    /**
     * Build a {@link CachingConnectionFactory} from the given properties.
     */
    private ConnectionFactory createConnectionFactory(String id, MessagingProperties.Rabbit rabbitProps) {
        CachingConnectionFactory cf = new CachingConnectionFactory();
        cf.setHost(rabbitProps.getHost());
        cf.setPort(rabbitProps.getPort());
        cf.setUsername(rabbitProps.getUsername());
        cf.setPassword(rabbitProps.getPassword());
        cf.setVirtualHost(rabbitProps.getVirtualHost());
        cf.setPublisherConfirmType(rabbitProps.isPublisherConfirm()
                ? CachingConnectionFactory.ConfirmType.CORRELATED
                : CachingConnectionFactory.ConfirmType.NONE);
        cf.setPublisherReturns(rabbitProps.isPublisherReturns());
        
        log.info("Created RabbitMQ ConnectionFactory [{}] -> {}:{} vhost={}",
                id,
                rabbitProps.getHost(),
                rabbitProps.getPort(),
                rabbitProps.getVirtualHost());
        
        return cf;
    }
    
    /**
     * Resolve the default bean id from a given map of candidates.
     */
    private <T> T resolveDefault(Map<String, T> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        
        String id = properties.getRabbitDefault();
        if (!StringUtils.hasText(id) || !candidates.containsKey(id)) {
            id = candidates.keySet().iterator().next();
        }
        return candidates.get(id);
    }
    
    @SuppressWarnings("unchecked")
    private AmqpAdmin resolveAmqpAdmin(String id) {
        Map<String, AmqpAdmin> beans = ApplicationContextUtils.getBean(RabbitBeanNames.RABBIT_ADMINS, Map.class);
        if (beans.isEmpty()) {
            return null;
        }
        if (!beans.containsKey(id)) {
            return resolveDefault(beans);
        }
        return beans.get(id);
    }
    
    // endregion
}
