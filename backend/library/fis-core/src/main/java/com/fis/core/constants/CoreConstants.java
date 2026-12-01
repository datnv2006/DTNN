package com.fis.core.constants;

import java.util.List;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CoreConstants {
    
    /**
     * Swagger/OpenAPI endpoints to exclude from request logging.
     */
    public static final List<String> SWAGGER_WHITELIST = List.of(
            "/v3/api-docs",
            "/v3/api-docs/**",
            "/v3/api-docs.yaml",
            "/v3/api-docs/*.yaml",
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/swagger-resources/**",
            "/webjars/**"
    );
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Language {
        public static final String EN = "en";
        public static final String VI = "vi";
    }
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class User {
        public static final String SYSTEM = "system";
        public static final String ADMIN = "admin";
    }
}
