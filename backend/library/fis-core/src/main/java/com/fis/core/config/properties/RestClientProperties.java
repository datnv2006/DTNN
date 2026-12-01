package com.fis.core.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @author Phuc Vu Minh
 * @since 18/08/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "rest.client")
public class RestClientProperties {
    
    /**
     * Turn on/off RestClient bean creation.
     */
    private boolean enabled = true;
    
    /**
     * Enable buffering to allow logging interceptors to read body multiple times.
     */
    private boolean bufferingEnabled = true;
    
    /**
     * Fully-qualified class names of RestClient.RequestInterceptor implementations
     * to be added into the builder in order.
     */
    private List<String> interceptors;
    
    /**
     * Optional default headers applied to every request.
     * Example: {"Accept":"application/json"}.
     */
    private Map<String, String> defaultHeaders;
    
    /**
     * Optional default status handler class.
     */
    private String defaultStatusHandlerClass;
    
    /**
     * HTTP status codes treated as NON-error.
     * Example: [404, 409]
     */
    private Set<Integer> nonErrorStatuses = Set.of();
}
