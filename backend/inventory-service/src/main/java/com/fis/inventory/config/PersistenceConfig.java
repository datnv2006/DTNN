package com.fis.inventory.config;

import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * @author Phuc Vu Minh
 * @since 17/08/2025
 */
@Configuration
@EnableJpaRepositories(basePackages = { "com.fis.inventory.repository" }, repositoryBaseClass = BaseRepositoryImpl.class)
@EntityScan(basePackages = { "com.fis.inventory.entity" })
@MapperScan(basePackages = { "com.fis.inventory.mapper" }, lazyInitialization = "true")
public class PersistenceConfig {

}
