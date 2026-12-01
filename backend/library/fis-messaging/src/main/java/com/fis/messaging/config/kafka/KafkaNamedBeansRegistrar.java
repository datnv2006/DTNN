package com.fis.messaging.config.kafka;

import com.fis.core.util.BeanDefinitionUtils;
import com.fis.messaging.constants.KafkaBeanNames;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.AdminClient;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.Ordered;
import org.springframework.core.PriorityOrdered;
import org.springframework.core.env.Environment;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.lang.NonNull;
import org.springframework.util.StringUtils;

import java.util.Set;

/**
 * Registers per-id named beans like:
 * - kafkaListenerContainerFactory#<id> -> from Map bean "kafkaListenerContainerFactories"
 * - (optional) kafkaProducerFactory#<id> / kafkaConsumerFactory#<id> / kafkaTemplate#<id>
 * <p>
 * It runs in definition phase (BDRPP), so bean names exist before @KafkaListener is processed.
 *
 * @author Phuc Vu Minh
 * @since 18/09/2025
 */
@Slf4j
@AutoConfiguration
public class KafkaNamedBeansRegistrar implements BeanDefinitionRegistryPostProcessor, EnvironmentAware, PriorityOrdered {
    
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
        // Find id under prefix "messaging.kafka.<id>."
        Set<String> ids = BeanDefinitionUtils.detectIdsPreferred(
                environment,
                "messaging.kafka",
                id -> StringUtils.hasText(id) && isCandidateId(id)
        );
        if (ids.isEmpty()) {
            return;
        }
        
        // Register bean definition for each id
        for (String id : ids) {
            registerProducerFactory(registry, id);
            registerConsumerFactory(registry, id);
            registerKafkaTemplate(registry, id);
            registerListenerContainerFactory(registry, id);
            registerKafkaAdmin(registry, id);
            registerKafkaAdminClient(registry, id);
        }
    }
    
    @Override
    public void postProcessBeanFactory(@NonNull ConfigurableListableBeanFactory beanFactory) {
        // No-op
    }
    
    // region Internals
    
    private void registerProducerFactory(BeanDefinitionRegistry registry, String id) {
        BeanDefinitionUtils.registerMapEntry(registry,
                KafkaBeanNames.Prefix.PRODUCER_FACTORY + id,
                KafkaBeanNames.KAFKA_PRODUCER_FACTORIES,
                BEAN_ID_DELIMITER,
                ProducerFactory.class);
    }
    
    private void registerConsumerFactory(BeanDefinitionRegistry registry, String id) {
        BeanDefinitionUtils.registerMapEntry(registry,
                KafkaBeanNames.Prefix.CONSUMER_FACTORY + id,
                KafkaBeanNames.KAFKA_CONSUMER_FACTORIES,
                BEAN_ID_DELIMITER,
                ConsumerFactory.class);
    }
    
    private void registerKafkaTemplate(BeanDefinitionRegistry registry, String id) {
        BeanDefinitionUtils.registerMapEntry(registry,
                KafkaBeanNames.Prefix.KAFKA_TEMPLATE + id,
                KafkaBeanNames.KAFKA_TEMPLATES,
                BEAN_ID_DELIMITER,
                KafkaTemplate.class);
    }
    
    private void registerListenerContainerFactory(BeanDefinitionRegistry registry, String id) {
        BeanDefinitionUtils.registerMapEntry(registry,
                KafkaBeanNames.Prefix.LISTENER_CONTAINER_FACTORY + id,
                KafkaBeanNames.KAFKA_LISTENER_CONTAINER_FACTORIES,
                BEAN_ID_DELIMITER,
                ConcurrentKafkaListenerContainerFactory.class);
        
        BeanDefinitionUtils.registerMapEntry(registry,
                KafkaBeanNames.Prefix.STRING_LISTENER_CONTAINER_FACTORY + id,
                KafkaBeanNames.KAFKA_STRING_LISTENER_CONTAINER_FACTORIES,
                BEAN_ID_DELIMITER,
                ConcurrentKafkaListenerContainerFactory.class);
        
        BeanDefinitionUtils.registerMapEntry(registry,
                KafkaBeanNames.Prefix.BYTES_LISTENER_CONTAINER_FACTORY + id,
                KafkaBeanNames.KAFKA_BYTES_LISTENER_CONTAINER_FACTORIES,
                BEAN_ID_DELIMITER,
                ConcurrentKafkaListenerContainerFactory.class);
    }
    
    private void registerKafkaAdmin(BeanDefinitionRegistry registry, String id) {
        BeanDefinitionUtils.registerMapEntry(registry,
                KafkaBeanNames.Prefix.KAFKA_ADMIN + id,
                KafkaBeanNames.KAFKA_ADMINS,
                BEAN_ID_DELIMITER,
                KafkaAdmin.class);
    }
    
    private void registerKafkaAdminClient(BeanDefinitionRegistry registry, String id) {
        BeanDefinitionUtils.registerMapEntry(registry,
                KafkaBeanNames.Prefix.KAFKA_ADMIN_CLIENT + id,
                KafkaBeanNames.KAFKA_ADMIN_CLIENTS,
                BEAN_ID_DELIMITER,
                AdminClient.class);
    }
    
    /**
     * Filter out non-id tokens if any (defensive).
     */
    private boolean isCandidateId(String id) {
        return !id.contains("[") && !id.equalsIgnoreCase("bootstrap-servers");
    }
    
    // endregion
}
