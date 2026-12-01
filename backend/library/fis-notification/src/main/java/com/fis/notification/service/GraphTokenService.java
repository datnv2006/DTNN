package com.fis.notification.service;

/**
 * @author Phuc Vu Minh
 * @since 16/12/2025
 */
public interface GraphTokenService {
    
    /**
     * Get a valid access token (cached).
     *
     * @return access token string
     */
    String getAccessToken();
}
