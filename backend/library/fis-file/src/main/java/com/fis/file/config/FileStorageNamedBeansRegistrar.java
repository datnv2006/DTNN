package com.fis.file.config;

import com.fis.core.util.BeanDefinitionUtils;
import com.fis.file.constants.FileStorageBeanNames;
import com.fis.file.service.FileStorageService;
import lombok.extern.slf4j.Slf4j;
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
 * @since 18/09/2025
 */
@Slf4j
@AutoConfiguration
public class FileStorageNamedBeansRegistrar implements BeanDefinitionRegistryPostProcessor, EnvironmentAware, PriorityOrdered {
    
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
        // Find id under prefix "file.storages.<id>."
        Set<String> ids = BeanDefinitionUtils.detectIdsPreferred(environment, "file.storages", StringUtils::hasText);
        if (ids.isEmpty()) {
            return;
        }
        
        // Register bean definition for each id
        for (String id : ids) {
            BeanDefinitionUtils.registerMapEntry(registry,
                    FileStorageBeanNames.Prefix.FILE_STORAGE_SERVICE + id,
                    FileStorageBeanNames.FILE_STORAGE_SERVICES,
                    BEAN_ID_DELIMITER,
                    FileStorageService.class);
        }
    }
    
    @Override
    public void postProcessBeanFactory(@NonNull ConfigurableListableBeanFactory beanFactory) {
        // No-op
    }
    
    // region Internals
    // endregion
}
