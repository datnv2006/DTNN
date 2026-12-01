package com.fis.notification.service.impl;

import com.fis.core.helper.RestClientHelper;
import com.fis.notification.config.properties.GraphMailProperties;
import com.fis.notification.exception.EmailException;
import com.fis.notification.model.response.OAuthTokenResponse;
import com.fis.notification.service.GraphTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.concurrent.locks.ReentrantLock;

/**
 * @author Phuc Vu Minh
 * @since 16/12/2025
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty({"mail-graph.tenant-id"})
public class GraphTokenServiceImpl implements GraphTokenService {
    
    private static final String SCOPE = "https://graph.microsoft.com/.default";
    
    private final RestClientHelper rest;
    private final GraphMailProperties props;
    
    private final ReentrantLock lock = new ReentrantLock();
    
    private volatile String cachedToken;
    private volatile Instant expiresAt;
    
    @Override
    public String getAccessToken() {
        if (isTokenValid()) {
            return cachedToken;
        }
        
        lock.lock();
        try {
            if (isTokenValid()) {
                return cachedToken;
            }
            OAuthTokenResponse response = acquireToken();
            this.cachedToken = response.getAccessToken();
            this.expiresAt = Instant.now().plusSeconds(response.getExpiresIn());
            
            return this.cachedToken;
        } finally {
            lock.unlock();
        }
    }
    
    // region Internals
    
    private boolean isTokenValid() {
        if (!StringUtils.hasText(cachedToken) || expiresAt == null) {
            return false;
        }
        
        Instant now = Instant.now();
        long skewSeconds = Math.max(0, props.getTokenSkewSeconds());
        
        return now.isBefore(expiresAt.minusSeconds(skewSeconds));
    }
    
    private OAuthTokenResponse acquireToken() {
        validateProps();
        
        String url = "https://login.microsoftonline.com/%s/oauth2/v2.0/token"
                .formatted(props.getTenantId());
        
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", props.getClientId());
        form.add("client_secret", props.getClientSecret());
        form.add("grant_type", "client_credentials");
        form.add("scope", SCOPE);
        
        try {
            return rest.postForm(url, new HttpHeaders(), form, OAuthTokenResponse.class);
        } catch (RuntimeException ex) {
            log.error("[mail-graph] acquire token failed", ex);
            throw new EmailException("Failed to acquire OAuth2 token for Microsoft Graph", ex);
        }
    }
    
    private void validateProps() {
        if (!StringUtils.hasText(props.getTenantId())) {
            throw new EmailException("mail-graph.tenant-id must not be blank", null);
        }
        if (!StringUtils.hasText(props.getClientId())) {
            throw new EmailException("mail-graph.client-id must not be blank", null);
        }
        if (!StringUtils.hasText(props.getClientSecret())) {
            throw new EmailException("mail-graph.client-secret must not be blank", null);
        }
    }
    
    // endregion
}
