package com.fis.core.config;

import com.fis.core.config.properties.BackendProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "backend.cors", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CorsConfig implements WebMvcConfigurer {
    
    private final BackendProperties backendProperties;
    
    @Override
    public void addCorsMappings(@NonNull CorsRegistry registry) {
        BackendProperties.Cors cors = backendProperties.getCors();
        
        cors.getPathPatterns().forEach(pattern -> registry.addMapping(pattern)
                .allowedOrigins(cors.getAllowedOrigins().toArray(new String[0]))
                .allowedMethods(cors.getAllowedMethods().toArray(new String[0]))
                .allowedHeaders(cors.getAllowedHeaders().toArray(new String[0])));
    }
}
