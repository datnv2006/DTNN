package com.fis.security.config.properties;

import com.fis.security.constants.SecurityConstants;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 20/08/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "keycloak")
public class KeycloakProperties {
    
    /**
     * Resolver mode: DEFAULT (fixed issuer-uri) or TOKEN (derive from token 'iss' claim).
     */
    private ResolverMode resolver = ResolverMode.DEFAULT;
    
    /**
     * Default issuer URI when resolver = DEFAULT.
     * e.g. <a href="https://sso.company.com/realms/master">https://sso.company.com/realms/master</a>
     */
    private String issuerUri;
    
    /**
     * Trusted issuers (optional, allowlist) for TOKEN mode. If empty, any 'iss' will be used.
     */
    private List<String> trustedIssuers;
    
    /**
     * Client ID to map resource_access roles (optional).
     * If null, only realm_access will be mapped unless you set fallbackToAzp = true.
     */
    private String clientId;
    
    /**
     * If true and clientId is null, will map roles from resource_access[azp].
     */
    private boolean fallbackToAzp = true;
    
    /**
     * Map realm_access roles as authorities.
     */
    private boolean mapRealmRoles = true;
    
    /**
     * Map resource_access roles as authorities.
     */
    private boolean mapClientRoles = true;
    
    /**
     * Authority prefix, e.g. "ROLE_".
     */
    private String rolePrefix = SecurityConstants.ROLE_PREFIX;
    
    /**
     * Acceptable clock skew for token validation.
     */
    private Duration clockSkew = Duration.ofSeconds(60);
    
    /**
     * Client-credentials configuration for service-to-service calls.
     */
    private ClientCredentials clientCredentials = new ClientCredentials();
    
    @Data
    public static class ClientCredentials {
        /**
         * Enable/disable client_credentials support wired by configuration.
         */
        private boolean enabled = false;
        
        /**
         * Registration ID used internally to identify this client.
         * Keep it unique within the application context.
         */
        private String registrationId = "keycloak-s2s";
        
        /**
         * Token endpoint URI (optional). If blank, it will be derived from issuerUri:
         * {issuerUri}/protocol/openid-connect/token
         */
        private String tokenUri;
        
        /**
         * OAuth2 client_id for service-to-service authentication.
         */
        private String clientId;
        
        /**
         * OAuth2 client_secret for service-to-service authentication.
         */
        private String clientSecret;
        
        /**
         * Client authentication method at token endpoint.<br>
         * BASIC -> Authorization: Basic base64(clientId:secret)<br>
         * POST  -> form field client_id/client_secret
         */
        private ClientAuthMethod clientAuthMethod = ClientAuthMethod.BASIC;
        
        /**
         * Optional scopes requested with client_credentials. Often not required for Keycloak;
         * configure only if your IdP uses custom scopes/audience mappings.
         */
        private List<String> scopes = Collections.emptyList();
        
        /**
         * Optional audience parameter for IdP that supports it.
         * Leave blank if not required by your realm/client configuration.
         */
        private String audience;
        
        /**
         * HTTP connect timeout for token requests.
         */
        private Duration connectTimeout = Duration.ofSeconds(5);
        
        /**
         * HTTP read timeout for token requests.
         */
        private Duration readTimeout = Duration.ofSeconds(30);
        
        /**
         * Enable buffering to allow logging interceptors to read body multiple times.
         */
        private boolean bufferingEnabled = true;
        
        /**
         * Default headers to append on every token request.
         */
        private Map<String, String> defaultHeaders = Collections.emptyMap();
        
        /**
         * Fully-qualified class names of extra ClientHttpRequestInterceptor to apply (in order).
         */
        private List<String> interceptors = Collections.emptyList();
    }
    
    public enum ClientAuthMethod {
        BASIC, POST
    }
    
    public enum ResolverMode {
        DEFAULT, TOKEN
    }
}
