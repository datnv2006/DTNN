package com.fis.security.interceptor;

import com.fis.security.config.properties.KeycloakProperties;
import com.fis.security.service.KeycloakS2STokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Injects "Authorization: Bearer <token>" for normal service requests.<br>
 * Preserves existing Authorization header if present.
 *
 * @author Phuc Vu Minh
 * @since 24/09/2025
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "keycloak.client-credentials", name = "enabled", havingValue = "true")
public class ClientCredentialsBearerAuthInterceptor implements ClientHttpRequestInterceptor {
    
    private final ObjectProvider<KeycloakS2STokenService> tokenServiceProvider;
    private final KeycloakProperties props;
    
    @Override
    @NonNull
    public ClientHttpResponse intercept(@NonNull HttpRequest request,
                                        @NonNull byte[] body,
                                        @NonNull ClientHttpRequestExecution execution) throws IOException {
        if (props.getClientCredentials().isEnabled()
                && !request.getHeaders().containsKey(HttpHeaders.AUTHORIZATION)) {
            KeycloakS2STokenService tokenService = tokenServiceProvider.getIfAvailable();
            if (tokenService != null) {
                String token = tokenService.getAccessToken();
                request.getHeaders().setBearerAuth(token);
            }
        }
        return execution.execute(request, body);
    }
}
