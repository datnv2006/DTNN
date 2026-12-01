package com.fis.jobrunr.base;

import org.springframework.beans.factory.config.BeanDefinition;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2023
 */
public enum BeanScope {
    SINGLETON(BeanDefinition.SCOPE_SINGLETON),
    PROTOYPE(BeanDefinition.SCOPE_PROTOTYPE);
    
    public final String value;
    
    BeanScope(String value) {
        this.value = value;
    }
}
