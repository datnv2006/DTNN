package com.fis.core.factory;

import lombok.Setter;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.lang.NonNull;

import java.util.Map;

/**
 * FactoryBean that returns an entry from a Map bean by key.
 * It avoids early instantiation by resolving the Map lazily at getObject().
 *
 * @author Phuc Vu Minh
 * @since 18/09/2025
 */
@Setter
public class MapEntryFactoryBean<T> implements FactoryBean<T>, BeanFactoryAware {
    
    private String mapBeanName;
    private String key;
    private Class<T> requiredType;
    private BeanFactory beanFactory;
    
    @Override
    @SuppressWarnings("unchecked")
    public T getObject() throws BeansException {
        Map<String, ?> map = (Map<String, ?>) beanFactory.getBean(this.mapBeanName);
        Object value = map.get(this.key);
        if (value == null) {
            throw new IllegalStateException("No entry '" + key + "' in Map bean '" + mapBeanName + "'.");
        }
        return (T) value;
    }
    
    @Override
    public Class<?> getObjectType() {
        return requiredType;
    }
    
    @Override
    public boolean isSingleton() {
        return FactoryBean.super.isSingleton();
    }
    
    @Override
    public void setBeanFactory(@NonNull BeanFactory beanFactory) throws BeansException {
        this.beanFactory = beanFactory;
    }
}
