package com.fis.integration.config;

import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Tự wire persistence cho fis-integration (mô phỏng {@code LoggingPersistenceConfig} của
 * fis-logging-processor). Entity + repository của library được nạp cùng EntityManagerFactory
 * của service tiêu thụ, nên service KHÔNG cần sửa PersistenceConfig của nó.
 *
 * <p>Được component-scan qua {@code com.fis.core.config.ComponentScanConfig} (đã thêm
 * {@code "com.fis.integration"}). {@code @EntityScan} gộp thêm package của library vào
 * {@code EntityScanPackages} sẵn có; {@code @EnableJpaRepositories} đăng ký repository của
 * library trên cùng EMF, dùng chung {@code repositoryBaseClass} với các service.</p>
 *
 * @author system
 * @since 2026-07-16
 */
@Configuration
@EntityScan(basePackages = "com.fis.integration.entity")
@EnableJpaRepositories(
        basePackages = "com.fis.integration.repository",
        repositoryBaseClass = BaseRepositoryImpl.class
)
public class IntegrationPersistenceConfig {
}
