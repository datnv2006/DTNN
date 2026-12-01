package com.fis.logging.config.properties;

import lombok.Data;
import org.slf4j.event.Level;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * @author Phuc Vu Minh
 * @since 03/09/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "logbook")
public class LogbookExtraProperties {
    
    private Writer writer = new Writer();
    
    @Data
    public static class Writer {
        private boolean enabled = true;
        
        /**
         * Optional SLF4J logger name.
         * If null/blank -> fallback to LoggerFactory.getLogger(Logbook.class).
         */
        private String loggerName;
        
        /**
         * Target SLF4J level for writing Logbook lines.
         */
        private Level level = Level.INFO;
    }
}
