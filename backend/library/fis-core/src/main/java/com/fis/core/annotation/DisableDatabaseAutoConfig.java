package com.fis.core.annotation;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JndiDataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.liquibase.LiquibaseAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;

import java.lang.annotation.*;

/**
 * @author Phuc Vu Minh
 * @since 15/08/2025
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@Component
@Import({DisableDatabaseAutoConfig.ExcludeDatabaseAutoConfig.class})
public @interface DisableDatabaseAutoConfig {
    
    @EnableAutoConfiguration(exclude = {
            // JDBC / DataSource
            DataSourceAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class,
            JdbcTemplateAutoConfiguration.class,
            JndiDataSourceAutoConfiguration.class,
            
            // JPA
            HibernateJpaAutoConfiguration.class,
            JpaRepositoriesAutoConfiguration.class,
            
            // Migrations
            FlywayAutoConfiguration.class,
            LiquibaseAutoConfiguration.class
    })
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    final class ExcludeDatabaseAutoConfig {
    }
}
