package com.fis.jobrunr.config;

import com.fis.core.helper.MessageHelper;
import org.jobrunr.jobs.mappers.JobMapper;
import org.jobrunr.server.JobActivator;
import org.jobrunr.storage.StorageProvider;
import org.jobrunr.storage.sql.common.SqlStorageProviderFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * JobRunR Configuration
 * Cấu hình JobRunR để sử dụng database storage và custom job activator
 * 
 * @author FIS Team
 * @since 2025-10-07
 */
@Configuration
public class JobRunrConfig {

    /**
     * Cấu hình StorageProvider để sử dụng database
     */
    @Bean
    @ConditionalOnMissingBean
    public StorageProvider storageProvider(DataSource dataSource, JobMapper jobMapper) {
        StorageProvider storageProvider = SqlStorageProviderFactory.using(dataSource);
        storageProvider.setJobMapper(jobMapper);
        return storageProvider;
    }

    /**
     * Custom JobActivator để Spring có thể inject dependencies vào job classes
     */
    @Bean
    public JobActivator jobActivator(ApplicationContext applicationContext) {
        return new SpringJobActivator(applicationContext);
    }
    
    /**
     * Custom JobActivator implementation
     */
    public static class SpringJobActivator implements JobActivator {
        
        private final ApplicationContext applicationContext;
        
        public SpringJobActivator(ApplicationContext applicationContext) {
            this.applicationContext = applicationContext;
        }
        
        @Override
        public <T> T activateJob(Class<T> jobClass) {
            try {
                return applicationContext.getBean(jobClass);
            } catch (Exception e) {
                try {
                    return jobClass.getDeclaredConstructor().newInstance();
                } catch (Exception ex) {
                    throw new RuntimeException(applicationContext.getBean(MessageHelper.class)
                            .getMessage("jobrunr.job.activate.error", jobClass.getName()), ex);
                }
            }
        }
    }
}
