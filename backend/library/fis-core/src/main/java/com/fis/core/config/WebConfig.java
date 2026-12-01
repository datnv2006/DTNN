package com.fis.core.config;

import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * @author Phuc Vu Minh
 * @since 25/08/2025
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {
    
    @Override
    public void addFormatters(@NonNull FormatterRegistry registry) {
        // Enable Boot's defaults (String -> Enum case-insensitive, Duration, Period, UUID, etc.)
        ApplicationConversionService.configure(registry);
    }
}
