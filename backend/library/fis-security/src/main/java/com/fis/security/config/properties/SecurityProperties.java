package com.fis.security.config.properties;

import com.fis.core.constants.CoreConstants;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.*;
import java.util.stream.Stream;

/**
 * @author Phuc Vu Minh
 * @since 20/08/2025
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "backend.security")
public class SecurityProperties {
    
    /**
     * If true, require a valid JWT for all non-whitelisted requests.
     * If false, requests are permitted even without JWT (but if a valid JWT is present,
     * SecurityContext will still be populated).
     */
    private boolean requireAuthentication = true;
    
    /**
     * Authorization mode:
     * - NONE  : no role/permission checks at web layer (only authentication if required).
     * - ROLES : check authorities from JWT (Keycloak roles mapping).
     * - CUSTOM: delegate to a custom AuthorizationManager (e.g. DB-permission filter).
     */
    private AuthorizationMode authorizationMode = AuthorizationMode.NONE;
    
    /**
     * If true, include DEFAULT_WHITELIST automatically.
     * You can still append your own patterns via 'whitelist'.
     */
    private boolean includeDefaultWhitelist = true;
    
    /**
     * Additional whitelist patterns from configuration.
     * Example: ["/public/**", "/actuator/health/**"]
     */
    private List<String> whitelist;
    
    /**
     * In-memory Basic users. If empty, no Basic users will be registered.<br>
     * Each password can be:<br>
     * - Already prefixed with an encoder id (e.g. "{bcrypt}...", "{noop}..."), OR<br>
     * - Raw (no prefix) — it will be encoded using {@link #basicPasswordEncoderId}.
     */
    private List<BasicUser> basicUsers = new ArrayList<>();
    
    /**
     * Default encoder id used for raw (non-prefixed) passwords in {@link #basicUsers}.
     * Use BCRYPT in production; NOOP is only suitable for local/dev.
     */
    private PasswordEncoderId basicPasswordEncoderId = PasswordEncoderId.NOOP;
    
    /**
     * Generic post-authentication filter configuration.
     * <p>
     * When enabled, any registered {@code Filter} beans implementing {@code PostAuthFilter}
     * will be added to the filter chain.
     * When disabled, all such beans are ignored, even if they exist.
     * </p>
     */
    private PostAuthFilterProperties postAuthFilter = new PostAuthFilterProperties();
    
    /**
     * Default whitelist patterns (Swagger/OpenAPI and common static endpoints).
     * Adjust as needed for your project.
     */
    private static final List<String> DEFAULT_WHITELIST = Stream.concat(
            Arrays.stream(new String[]{
                    "/",
                    "/error",
                    "/login",
                    "/logout",
                    "/oauth2/**",
                    "/health",
                    "/actuator/**",
                    "/favicon.ico",
                    "/css/**",
                    "/js/**",
                    "/images/**"
            }),
            CoreConstants.SWAGGER_WHITELIST.stream()
    ).toList();
    
    /**
     * Returns the merged whitelist (unique, ordered).
     */
    public String[] getEffectiveWhitelist() {
        Set<String> merged = new LinkedHashSet<>();
        if (includeDefaultWhitelist) {
            merged.addAll(DEFAULT_WHITELIST);
        }
        if (whitelist != null && !whitelist.isEmpty()) {
            merged.addAll(whitelist);
        }
        return merged.toArray(new String[0]);
    }
    
    @Data
    public static class PostAuthFilterProperties {
        /**
         * Master toggle for all post-authentication filters.
         * <p>
         * Default: {@code false}.
         * </p>
         */
        private boolean enabled = false;
    }
    
    public enum AuthorizationMode {
        NONE, ROLES, CUSTOM
    }
    
    /**
     * Algorithm identifiers for DelegatingPasswordEncoder.
     */
    public enum PasswordEncoderId {
        BCRYPT("bcrypt"),
        NOOP("noop"),
        PBKDF2("pbkdf2"),
        SCRYPT("scrypt"),
        ARGON2("argon2");
        
        private final String id;
        
        PasswordEncoderId(String id) {
            this.id = id;
        }
        
        public String id() {
            return id;
        }
    }
    
    /**
     * Single in-memory Basic user specification.
     */
    @Data
    public static class BasicUser {
        /**
         * Unique username.
         */
        private String username;
        
        /**
         * Password value.<br>
         * - May include "{id}" prefix (e.g. "{bcrypt}...").<br>
         * - If no prefix, it will be encoded using {@link #basicPasswordEncoderId}.
         */
        private String password;
        
        /**
         * Roles without "ROLE_" prefix (e.g. ["ADMIN","USER"]).
         */
        private List<String> roles = new ArrayList<>();
        
        /**
         * Enable/disable this user (default: true).
         */
        private boolean enabled = true;
    }
}
