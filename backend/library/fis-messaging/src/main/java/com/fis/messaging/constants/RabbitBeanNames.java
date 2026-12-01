package com.fis.messaging.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 19/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RabbitBeanNames {
    
    public static final String RABBIT_CONNECTION_FACTORIES = "rabbitConnectionFactories";
    public static final String DEFAULT_RABBIT_CONNECTION_FACTORY = "rabbitConnectionFactory";
    
    public static final String RABBIT_TEMPLATES = "rabbitTemplates";
    public static final String DEFAULT_RABBIT_TEMPLATE = "rabbitTemplate";
    
    public static final String RABBIT_LISTENER_CONTAINER_FACTORIES = "rabbitListenerContainerFactories";
    public static final String DEFAULT_RABBIT_LISTENER_CONTAINER_FACTORY = "rabbitListenerContainerFactory";
    
    public static final String RABBIT_ADMINS = "rabbitAdmins";
    public static final String DEFAULT_RABBIT_ADMIN = "rabbitAdmin";
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Prefix {
        public static final String RABBIT_CONNECTION_FACTORY = "rabbitConnectionFactory#";
        public static final String RABBIT_TEMPLATE = "rabbitTemplate#";
        public static final String RABBIT_LISTENER_CONTAINER_FACTORY = "rabbitListenerContainerFactory#";
        public static final String RABBIT_ADMIN = "rabbitAdmin#";
    }
}
