package com.fis.security.service;

import org.springframework.lang.NonNull;

/**
 * @author Phuc Vu Minh
 * @since 24/09/2025
 */
public interface KeycloakS2STokenService {
    
    /**
     * Get a cached token or obtain a new one when expired.
     *
     * @return JWT access token string
     */
    @NonNull
    String getAccessToken();
}
