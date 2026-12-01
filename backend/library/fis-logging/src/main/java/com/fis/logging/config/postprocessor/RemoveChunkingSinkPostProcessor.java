package com.fis.logging.config.postprocessor;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.PriorityOrdered;
import org.springframework.stereotype.Component;

/**
 * Demote Logbook's auto-configured 'chunkingSink' by clearing its primary flag.
 * Keep the bean available, but it will no longer be selected as the primary Sink.
 *
 * @author Phuc Vu Minh
 * @since 04/09/2025
 */
@Component
public class RemoveChunkingSinkPostProcessor implements BeanDefinitionRegistryPostProcessor, PriorityOrdered {
    
    private static final String BEAN_NAME = "chunkingSink";
    
    @Override
    public void postProcessBeanDefinitionRegistry(BeanDefinitionRegistry registry) throws BeansException {
        if (registry.containsBeanDefinition(BEAN_NAME)) {
            registry.removeBeanDefinition(BEAN_NAME);
        }
    }
    
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
