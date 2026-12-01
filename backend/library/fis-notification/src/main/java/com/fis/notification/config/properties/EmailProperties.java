package com.fis.notification.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * @author Phuc Vu Minh
 * @since 28/10/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "notification.mail")
public class EmailProperties {
    
    /**
     * Default "from" address (e.g., no-reply@domain).
     */
    private String from;
    
    /**
     * Personal name paired with "from" (e.g., "FIS Notification").
     */
    private String personal;
    
    /**
     * Default reply-to address.
     */
    private String replyTo;
    
    /**
     * If true, force From = authenticated username.
     */
    private boolean preferAuthUserAsFrom = true;
}
