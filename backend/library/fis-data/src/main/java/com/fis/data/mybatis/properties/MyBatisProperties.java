package com.fis.data.mybatis.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * @author Phuc Vu Minh
 * @since 15/08/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "mybatis")
public class MyBatisProperties {
    
    /**
     * Whether MyBatis should be enabled.
     */
    private boolean enabled = true;
}
