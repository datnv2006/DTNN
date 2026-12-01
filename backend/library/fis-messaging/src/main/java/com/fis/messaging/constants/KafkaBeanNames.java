package com.fis.messaging.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 16/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class KafkaBeanNames {
    
    public static final String KAFKA_PRODUCER_FACTORIES = "kafkaProducerFactories";
    public static final String DEFAULT_KAFKA_PRODUCER_FACTORY = "kafkaProducerFactory";
    
    public static final String KAFKA_TEMPLATES = "kafkaTemplates";
    public static final String DEFAULT_KAFKA_TEMPLATE = "kafkaTemplate";
    
    public static final String KAFKA_CONSUMER_FACTORIES = "kafkaConsumerFactories";
    public static final String DEFAULT_KAFKA_CONSUMER_FACTORY = "kafkaConsumerFactory";
    
    public static final String KAFKA_LISTENER_CONTAINER_FACTORIES = "kafkaListenerContainerFactories";
    public static final String DEFAULT_KAFKA_LISTENER_CONTAINER_FACTORY = "kafkaListenerContainerFactory";
    
    public static final String KAFKA_STRING_LISTENER_CONTAINER_FACTORIES = "kafkaStringListenerContainerFactories";
    public static final String DEFAULT_KAFKA_STRING_LISTENER_CONTAINER_FACTORY = "kafkaStringListenerContainerFactory";
    
    public static final String KAFKA_BYTES_LISTENER_CONTAINER_FACTORIES = "kafkaBytesListenerContainerFactories";
    public static final String DEFAULT_KAFKA_BYTES_LISTENER_CONTAINER_FACTORY = "kafkaBytesListenerContainerFactory";
    
    public static final String KAFKA_ADMINS = "kafkaAdmins";
    public static final String DEFAULT_KAFKA_ADMIN = "kafkaAdmin";
    
    public static final String KAFKA_ADMIN_CLIENTS = "kafkaAdminClients";
    public static final String DEFAULT_KAFKA_ADMIN_CLIENT = "kafkaAdminClient";
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Prefix {
        public static final String PRODUCER_FACTORY = "kafkaProducerFactory#";
        public static final String KAFKA_TEMPLATE = "kafkaTemplate#";
        public static final String CONSUMER_FACTORY = "kafkaConsumerFactory#";
        public static final String LISTENER_CONTAINER_FACTORY = "kafkaListenerContainerFactory#";
        public static final String STRING_LISTENER_CONTAINER_FACTORY = "kafkaListenerContainerFactory#string#";
        public static final String BYTES_LISTENER_CONTAINER_FACTORY = "kafkaListenerContainerFactory#bytes#";
        public static final String KAFKA_ADMIN = "kafkaAdmin#";
        public static final String KAFKA_ADMIN_CLIENT = "kafkaAdminClient#";
    }
}
