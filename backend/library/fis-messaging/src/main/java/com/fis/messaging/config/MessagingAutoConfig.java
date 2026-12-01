package com.fis.messaging.config;

import com.fis.messaging.config.kafka.KafkaMessagingAutoConfig;
import com.fis.messaging.config.properties.MessagingProperties;
import com.fis.messaging.config.rabbit.RabbitMessagingAutoConfig;
import com.fis.messaging.constants.KafkaBeanNames;
import com.fis.messaging.constants.RabbitBeanNames;
import com.fis.messaging.core.MessagePublisher;
import com.fis.messaging.core.MessagingClientRegistry;
import com.fis.messaging.core.impl.DefaultMessagePublisher;
import com.fis.messaging.core.impl.DefaultMessagingClientRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Auto-configuration that exposes a shared {@link MessagingClientRegistry}.
 *
 * @author Phuc Vu Minh
 * @since 19/09/2025
 */
@Slf4j
@RequiredArgsConstructor
@ConditionalOnClass({MessagingClientRegistry.class, DefaultMessagingClientRegistry.class})
@AutoConfiguration(after = {KafkaMessagingAutoConfig.class, RabbitMessagingAutoConfig.class})
public class MessagingAutoConfig {
    
    private final MessagingProperties properties;
    
    /**
     * Build the unified {@link MessagingClientRegistry}.
     *
     * @param kafkaTemplatesProvider  optional provider for Kafka templates map
     * @param rabbitTemplatesProvider optional provider for Rabbit templates map
     * @return registry that merges Kafka & Rabbit clients
     */
    @Bean
    @ConditionalOnMissingBean(MessagingClientRegistry.class)
    public MessagingClientRegistry messagingClientRegistry(
            // BẮT BUỘC có @Qualifier: inject Map<String, X> KHÔNG kèm qualifier thì Spring gom
            // mọi bean kiểu X và khóa theo TÊN BEAN (được {"kafkaTemplate": <default>}), chứ không
            // lấy bean map `kafkaTemplates` khóa theo CONNECTION ID. Thiếu qualifier thì
            // registry.kafka("audit") / kafka("httplog") luôn ném "Kafka connection not found"
            // — chỉ nhánh mặc định kafka() chạy được (do fallback lấy phần tử đầu).
            @Qualifier(KafkaBeanNames.KAFKA_TEMPLATES)
            ObjectProvider<Map<String, KafkaTemplate<String, Object>>> kafkaTemplatesProvider,
            @Qualifier(RabbitBeanNames.RABBIT_TEMPLATES)
            ObjectProvider<Map<String, RabbitTemplate>> rabbitTemplatesProvider) {
        
        // Get existing maps if present; otherwise use empty LinkedHashMap for stable iteration order
        Map<String, KafkaTemplate<String, Object>> kafkaTemplates =
                kafkaTemplatesProvider.getIfAvailable(LinkedHashMap::new);
        Map<String, RabbitTemplate> rabbitTemplates =
                rabbitTemplatesProvider.getIfAvailable(LinkedHashMap::new);
        
        String kafkaDefault = resolveDefaultOrNull(properties.getKafkaDefault(), kafkaTemplates);
        String rabbitDefault = resolveDefaultOrNull(properties.getRabbitDefault(), rabbitTemplates);
        
        if (kafkaTemplates.isEmpty() && rabbitTemplates.isEmpty()) {
            log.warn("No Kafka or Rabbit templates found; MessagingClientRegistry will be empty.");
        }
        
        return new DefaultMessagingClientRegistry(kafkaTemplates, rabbitTemplates, kafkaDefault, rabbitDefault);
    }
    
    /**
     * Create a default {@link MessagePublisher} if the application did not define one.
     *
     * @param registry messaging client registry
     * @return default message publisher
     */
    @Bean
    @ConditionalOnMissingBean
    public MessagePublisher messagePublisher(MessagingClientRegistry registry) {
        return new DefaultMessagePublisher(registry);
    }
    
    // region Helpers
    
    /**
     * Resolve default key from preferred name or first entry; returns null if map is empty.
     */
    private static <T> String resolveDefaultOrNull(String preferred, Map<String, T> map) {
        if (preferred != null && !preferred.isBlank() && map.containsKey(preferred)) {
            return preferred;
        }
        if (!map.isEmpty()) {
            return map.keySet().iterator().next();
        }
        return null;
    }
    
    // endregion
}
