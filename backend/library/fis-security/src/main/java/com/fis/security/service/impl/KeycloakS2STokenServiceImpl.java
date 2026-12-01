package com.fis.security.service.impl;

import com.fis.security.config.properties.KeycloakProperties;
import com.fis.security.service.KeycloakS2STokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.stereotype.Service;

/**
 * Provides access tokens using client_credentials.<br>
 * Tokens are cached by AuthorizedClientManager until expiry.
 *
 * @author Phuc Vu Minh
 * @since 24/09/2025
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "keycloak.client-credentials", name = "enabled", havingValue = "true")
public class KeycloakS2STokenServiceImpl implements KeycloakS2STokenService {
    
    private final OAuth2AuthorizedClientManager s2sAuthorizedClientManager;
    private final AnonymousAuthenticationToken s2sMachinePrincipal;
    private final KeycloakProperties props;
    
    @NonNull
    @Override
    public String getAccessToken() {
        String registrationId = props.getClientCredentials().getRegistrationId();
        
        OAuth2AuthorizeRequest req = OAuth2AuthorizeRequest
                .withClientRegistrationId(registrationId)
                .principal(s2sMachinePrincipal)
                .build();
        
        OAuth2AuthorizedClient client = s2sAuthorizedClientManager.authorize(req);
        if (client == null || client.getAccessToken() == null) {
            throw new IllegalStateException("Failed to obtain access token for registrationId=" + registrationId);
        }
        return client.getAccessToken().getTokenValue();
    }
}
