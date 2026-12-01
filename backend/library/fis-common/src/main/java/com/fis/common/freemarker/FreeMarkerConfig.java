package com.fis.common.freemarker;

import freemarker.cache.StringTemplateLoader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.view.freemarker.FreeMarkerConfigurer;

import java.util.Properties;

import static freemarker.core.Configurable.*;
import static freemarker.template.Configuration.*;

/**
 * @author Phuc Vu Minh
 * @since 05/11/2025
 */
@Configuration
public class FreeMarkerConfig {
    
    @Bean
    public StringTemplateLoader stringTemplateLoader() {
        return new StringTemplateLoader();
    }
    
    @Bean
    public FreeMarkerConfigurer freeMarkerConfigurer(
            StringTemplateLoader loader,
            @Value("${freemarker.template-update-delay-ms:5000}") long updateDelayMs) {
        FreeMarkerConfigurer configurer = new FreeMarkerConfigurer();
        
        // FreeMarker core settings
        Properties settings = new Properties();
        settings.put(TEMPLATE_EXCEPTION_HANDLER_KEY, "ignore");
        settings.put(LOG_TEMPLATE_EXCEPTIONS_KEY, "false");
        settings.put(WRAP_UNCHECKED_EXCEPTIONS_KEY, "true");
        settings.put(CACHE_STORAGE_KEY, "strong:256, soft:1024");
        settings.put(TEMPLATE_UPDATE_DELAY_KEY, String.valueOf(updateDelayMs));
        settings.put(DEFAULT_ENCODING_KEY, "UTF-8");
        settings.put(NUMBER_FORMAT_KEY, "0.######");
        settings.put(RECOGNIZE_STANDARD_FILE_EXTENSIONS_KEY, "true");
        
        // Apply settings
        configurer.setFreemarkerSettings(settings);
        
        // Add custom StringTemplateLoader
        configurer.setPreTemplateLoaders(loader);
        
        return configurer;
    }
}
