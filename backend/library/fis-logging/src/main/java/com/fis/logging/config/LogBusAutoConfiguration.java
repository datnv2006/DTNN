package com.fis.logging.config;

import com.fis.core.constants.CoreBeanNames;
import com.fis.logging.bus.SpringLogEventBus;
import com.fis.logging.config.properties.LoggingProperties;
import com.fis.logging.spi.LogEventBus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;

import java.util.Optional;
import java.util.concurrent.Executor;

/**
 * @author Phuc Vu Minh
 * @since 13/11/2025
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "logging.bus", name = "enabled", havingValue = "true")
public class LogBusAutoConfiguration {
    
    /**
     * Provide a LogEventBus backed by a bounded queue and a single consumer
     * running on APP_TASK_EXECUTOR. Fallback to CORE_TASK_EXECUTOR if missing.
     *
     * @param publisher application event publisher (targets @EventListener, etc.)
     * @param props     logging properties
     * @param appExec   provider for APP_TASK_EXECUTOR
     * @param coreExec  provider for CORE_TASK_EXECUTOR
     * @return LogEventBus bean
     */
    @Bean
    @ConditionalOnMissingBean(LogEventBus.class)
    public LogEventBus logEventBus(
            ApplicationEventPublisher publisher,
            LoggingProperties props,
            @Qualifier(CoreBeanNames.APP_TASK_EXECUTOR) ObjectProvider<Executor> appExec,
            @Qualifier(CoreBeanNames.CORE_TASK_EXECUTOR) ObjectProvider<Executor> coreExec
    ) {
        Executor executor = Optional.ofNullable(appExec.getIfAvailable())
                .or(() -> Optional.ofNullable(coreExec.getIfAvailable()))
                .orElseThrow(() -> new IllegalStateException(
                        "No suitable Executor for LogEventBus. Provide APP_TASK_EXECUTOR or CORE_TASK_EXECUTOR."));
        return new SpringLogEventBus(publisher, executor, props.getBus().getCapacity());
    }
}
