package com.fis.notification.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * @author Phuc Vu Minh
 * @since 16/12/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "mail-graph")
public class GraphMailProperties {
    
    private String tenantId;
    private String clientId;
    private String clientSecret;
    
    /**
     * Sender mailbox (UPN/email) used in /users/{sender}/sendMail
     */
    private String sender;
    
    private String replyTo;
    
    private boolean saveToSentItems = true;
    
    private String graphBaseUrl = "https://graph.microsoft.com/v1.0";
    
    /**
     * Token expiration skew (seconds).
     * Token will be considered expired earlier than actual expiry time.
     */
    private long tokenSkewSeconds = 60;
}
