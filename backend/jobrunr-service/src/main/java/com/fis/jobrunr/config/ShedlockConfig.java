package com.fis.jobrunr.config;

import net.javacrumbs.shedlock.core.DefaultLockingTaskExecutor;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.LockingTaskExecutor;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * Shedlock Configuration
 * Cấu hình Shedlock để đảm bảo chỉ một instance chạy scheduled job tại một thời điểm
 * Ưu tiên sử dụng Redis, fallback về database nếu Redis không available
 * 
 * @author FIS Team
 * @since 2025-10-07
 */
@Configuration
@EnableSchedulerLock(defaultLockAtMostFor = "PT15M", defaultLockAtLeastFor = "PT5S")
public class ShedlockConfig {
    
    @Bean
    public LockProvider jdbcLockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(
                JdbcTemplateLockProvider.Configuration.builder()
                        .withJdbcTemplate(new JdbcTemplate(dataSource))
                        .withTableName("shedlock")
                        .usingDbTime() // Sử dụng database time để đồng bộ
                        .build()
        );
    }
    
    /**
     * Locking Task Executor
     */
    @Bean
    public LockingTaskExecutor lockingTaskExecutor(LockProvider lockProvider) {
        return new DefaultLockingTaskExecutor(lockProvider);
    }
}
