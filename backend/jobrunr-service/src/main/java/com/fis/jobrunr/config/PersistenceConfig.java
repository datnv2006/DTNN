package com.fis.jobrunr.config;

import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@Configuration
@EnableJpaRepositories(basePackages = "com.fis.jobrunr.repository", repositoryBaseClass = BaseRepositoryImpl.class)
@EntityScan(basePackages = "com.fis.jobrunr.entity")
public class PersistenceConfig {
}
