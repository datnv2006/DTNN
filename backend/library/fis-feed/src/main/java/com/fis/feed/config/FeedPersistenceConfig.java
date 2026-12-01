package com.fis.feed.config;

import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Tự wire persistence Oracle cho fis-feed (đúng khuôn {@code AuditPersistenceConfig}): entity
 * {@code FeedConfig}/{@code FeedField} và repository của library nạp cùng EntityManagerFactory của service
 * tiêu thụ, service KHÔNG phải sửa PersistenceConfig của nó. Được component-scan qua
 * {@code ComponentScanConfig} ({@code "com.fis.feed"}).
 */
@Configuration
@EntityScan(basePackages = "com.fis.feed.entity")
@EnableJpaRepositories(
        basePackages = "com.fis.feed.repository",
        repositoryBaseClass = BaseRepositoryImpl.class
)
public class FeedPersistenceConfig {
}
