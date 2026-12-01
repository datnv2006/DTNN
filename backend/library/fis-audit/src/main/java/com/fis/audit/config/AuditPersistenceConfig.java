package com.fis.audit.config;

import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Tự wire persistence Oracle cho fis-audit (theo đúng khuôn {@code IntegrationPersistenceConfig}
 * của fis-integration). Entity {@code AuditConfig} + repository của library được nạp cùng
 * EntityManagerFactory của service tiêu thụ, nên service KHÔNG cần sửa PersistenceConfig của nó.
 *
 * <p>Được component-scan qua {@code com.fis.core.config.ComponentScanConfig} (đã thêm
 * {@code "com.fis.audit"}). {@code @EntityScan} gộp thêm package của library vào
 * {@code EntityScanPackages} sẵn có; {@code @EnableJpaRepositories} đăng ký repository của
 * library trên cùng EMF, dùng chung {@code repositoryBaseClass} với các service.</p>
 *
 * <p>Phần MongoDB ({@code audit_log}/{@code table_log}/{@code column_log}) wire riêng ở
 * {@link AuditConsumerConfig} — hai kho dữ liệu khác nhau nên tách hai config cho rõ.</p>
 *
 * @since 11/08/2026
 */
@Configuration
@EntityScan(basePackages = "com.fis.audit.entity")
@EnableJpaRepositories(
        basePackages = "com.fis.audit.repository.jpa",
        repositoryBaseClass = BaseRepositoryImpl.class
)
public class AuditPersistenceConfig {
}
