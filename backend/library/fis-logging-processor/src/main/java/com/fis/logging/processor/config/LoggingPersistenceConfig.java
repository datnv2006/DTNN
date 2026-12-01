package com.fis.logging.processor.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

/**
 * Bật MongoDB repositories cho HTTP exchange log (access_log / http_client_exchange_log).
 *
 * @author Phuc Vu Minh
 * @since 13/11/2025
 */
@Configuration
@EnableMongoRepositories(basePackages = {"com.fis.logging.processor.repository"})
public class LoggingPersistenceConfig {

}
