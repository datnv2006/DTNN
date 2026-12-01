package com.fis.core.config.properties;

import com.fis.core.constants.CoreConstants;
import com.fis.core.constants.CoreHttpHeader;
import lombok.Data;
import org.slf4j.event.Level;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "backend")
public class BackendProperties {
    
    private List<String> messageBasenames;
    private String defaultLocale = CoreConstants.Language.VI;
    
    private HttpHeaderName httpHeaderName = new HttpHeaderName();
    private Response response = new Response();
    private Monitor monitor = new Monitor();
    private Cors cors = new Cors();
    
    @Data
    public static class Monitor {
        private ThreadPools threadpools = new ThreadPools();
        
        @Data
        public static class ThreadPools {
            /**
             * Enable/disable periodic logging of thread pool states.
             */
            private boolean enabled = true;
            
            private Level logLevel = Level.DEBUG;
            
            /**
             * Initial delay before first log run (supports '10s', '1m', ...).
             */
            private String initialDelay = "10s";
            
            /**
             * Delay between log runs.
             */
            private String delay = "30s";
        }
    }
    
    @Data
    public static class Response {
        /**
         * Whether to enrich ApiResponse<?> before writing to the body.
         */
        private boolean enrichEnabled = true;
        
        /**
         * Whether to automatically set X-Request-Id header on responses.
         * <p>
         * Default: {@code true} for easier tracing across microservices.
         * Set to {@code false} if the header is already handled by upstream
         * gateway or load balancer to avoid duplicates.
         */
        private boolean setRequestIdHeader = true;
    }
    
    @Data
    public static class HttpHeaderName {
        private String language = CoreHttpHeader.LANGUAGE;
        private String tenantId = CoreHttpHeader.TENANT_ID;
        private String requestId = CoreHttpHeader.REQUEST_ID;
    }
    
    @Data
    public static class Cors {
        /**
         * Whether CORS is enabled.
         */
        private boolean enabled = false;
        
        /**
         * Allowed origins. Default: ["*"]
         */
        private List<String> allowedOrigins = List.of("*");
        
        /**
         * Allowed HTTP methods. Default: ["*"]
         */
        private List<String> allowedMethods = List.of("*");
        
        /**
         * Allowed HTTP headers. Default: ["*"]
         */
        private List<String> allowedHeaders = List.of("*");
        
        /**
         * URL patterns to apply CORS. Default: ["/**"]
         */
        private List<String> pathPatterns = List.of("/**");
    }
}
