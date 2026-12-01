package com.fis.data.config;

import org.mybatis.spring.boot.autoconfigure.MybatisAutoConfiguration;
import org.mybatis.spring.boot.autoconfigure.MybatisLanguageDriverAutoConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * @author Phuc Vu Minh
 * @since 15/08/2025
 */
@Configuration
@ConditionalOnProperty(prefix = "mybatis", name = "enabled", havingValue = "false")
@EnableAutoConfiguration(exclude = {MybatisAutoConfiguration.class, MybatisLanguageDriverAutoConfiguration.class})
public class DisableMybatisAutoConfig {

}
