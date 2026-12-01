package com.fis.messaging.config.rabbit;

import com.fis.core.util.BeanDefinitionUtils;
import com.fis.messaging.constants.RabbitBeanNames;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.Ordered;
import org.springframework.core.PriorityOrdered;
import org.springframework.core.env.Environment;
import org.springframework.lang.NonNull;
import org.springframework.util.StringUtils;

import java.util.Set;

/**
 * @author Phuc Vu Minh
 * @since 20/09/2025
 */
@Slf4j
@AutoConfiguration
public class RabbitNamedBeansRegistrar implements BeanDefinitionRegistryPostProcessor, EnvironmentAware, PriorityOrdered {
    
    private static final String BEAN_ID_DELIMITER = "#";
    
    private Environment environment;
    
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
    
    @Override
    public void setEnvironment(@NonNull Environment environment) {
        this.environment = environment;
    }
    
    @Override
    public void postProcessBeanDefinitionRegistry(@NonNull BeanDefinitionRegistry registry) {
        // Find id under prefix "messaging.rabbit.<id>."
        Set<String> ids = BeanDefinitionUtils.detectIdsPreferred(
                environment,
                "messaging.rabbit",
                id -> StringUtils.hasText(id) && isCandidateId(id)
        );
        if (ids.isEmpty()) {
            return;
        }
        
        // Register bean definition for each id
        for (String id : ids) {
            registerConnectionFactory(registry, id);
            registerRabbitTemplate(registry, id);
            registerListenerContainerFactory(registry, id);
            registerRabbitAdmin(registry, id);
        }
    }
    
    @Override
    public void postProcessBeanFactory(@NonNull ConfigurableListableBeanFactory beanFactory) {
        // No-op
    }
    
    // region Internals
    
    private void registerConnectionFactory(BeanDefinitionRegistry registry, String id) {
        BeanDefinitionUtils.registerMapEntry(registry,
                RabbitBeanNames.Prefix.RABBIT_CONNECTION_FACTORY + id,
                RabbitBeanNames.RABBIT_CONNECTION_FACTORIES,
                BEAN_ID_DELIMITER,
                ConnectionFactory.class);
    }
    
    private void registerRabbitTemplate(BeanDefinitionRegistry registry, String id) {
        BeanDefinitionUtils.registerMapEntry(registry,
                RabbitBeanNames.Prefix.RABBIT_TEMPLATE + id,
                RabbitBeanNames.RABBIT_TEMPLATES,
                BEAN_ID_DELIMITER,
                RabbitTemplate.class);
    }
    
    private void registerListenerContainerFactory(BeanDefinitionRegistry registry, String id) {
        BeanDefinitionUtils.registerMapEntry(registry,
                RabbitBeanNames.Prefix.RABBIT_LISTENER_CONTAINER_FACTORY + id,
                RabbitBeanNames.RABBIT_LISTENER_CONTAINER_FACTORIES,
                BEAN_ID_DELIMITER,
                SimpleRabbitListenerContainerFactory.class);
    }
    
    private void registerRabbitAdmin(BeanDefinitionRegistry registry, String id) {
        BeanDefinitionUtils.registerMapEntry(registry,
                RabbitBeanNames.Prefix.RABBIT_ADMIN + id,
                RabbitBeanNames.RABBIT_ADMINS,
                BEAN_ID_DELIMITER,
                AmqpAdmin.class);
    }
    
    /**
     * Filter out non-id tokens if any (defensive).
     */
    private boolean isCandidateId(String id) {
        return !id.contains("[");
    }
    
    // endregion
}
