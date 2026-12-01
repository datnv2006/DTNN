package com.fis.security.config.client;

import com.fis.security.config.properties.KeycloakProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.*;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * OAuth2 client_credentials wiring using RestClient-based token client.
 *
 * @author Phuc Vu Minh
 * @since 24/09/2025
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "keycloak.client-credentials", name = "enabled", havingValue = "true")
public class KeycloakS2SClientConfig {
    
    private final KeycloakProperties props;
    
    @Bean
    public ClientRegistrationRepository s2sClientRegistrationRepository() {
        return new InMemoryClientRegistrationRepository(buildRegistration(props));
    }
    
    @Bean
    public OAuth2AuthorizedClientService s2sAuthorizedClientService(ClientRegistrationRepository repo) {
        return new InMemoryOAuth2AuthorizedClientService(repo);
    }
    
    @Bean
    public OAuth2AuthorizedClientManager s2sAuthorizedClientManager(
            ClientRegistrationRepository repo,
            OAuth2AuthorizedClientService svc,
            @Qualifier("oauth2TokenRestClient") RestClient oauth2TokenRestClient) {
        RestClientClientCredentialsTokenResponseClient tokenClient = new RestClientClientCredentialsTokenResponseClient();
        tokenClient.setRestClient(oauth2TokenRestClient);
        
        applyAudienceParameter(tokenClient, props.getClientCredentials().getAudience());
        
        ClientCredentialsOAuth2AuthorizedClientProvider provider = new ClientCredentialsOAuth2AuthorizedClientProvider();
        provider.setAccessTokenResponseClient(tokenClient);
        
        AuthorizedClientServiceOAuth2AuthorizedClientManager mng = new AuthorizedClientServiceOAuth2AuthorizedClientManager(repo, svc);
        mng.setAuthorizedClientProvider(provider);
        return mng;
    }
    
    @Bean
    public AnonymousAuthenticationToken s2sMachinePrincipal() {
        return new AnonymousAuthenticationToken(
                "machine-key", "s2s", AuthorityUtils.createAuthorityList("ROLE_SYSTEM"));
    }
    
    // region Helpers
    
    private static void applyAudienceParameter(
            @NonNull RestClientClientCredentialsTokenResponseClient tokenClient,
            @Nullable String audience) {
        if (!StringUtils.hasText(audience)) {
            return;
        }
        
        tokenClient.addParametersConverter(req -> {
            MultiValueMap<String, String> extra = new LinkedMultiValueMap<>();
            extra.add("audience", audience);
            return extra; // Merged with default params (grant_type, scope, ...)
        });
    }
    
    private static ClientRegistration buildRegistration(@NonNull KeycloakProperties p) {
        KeycloakProperties.ClientCredentials cc = p.getClientCredentials();
        
        String tokenUri = (cc.getTokenUri() != null && !cc.getTokenUri().isBlank())
                ? cc.getTokenUri()
                : normalizeIssuer(p.getIssuerUri()) + "/protocol/openid-connect/token";
        
        ClientAuthenticationMethod cam = (cc.getClientAuthMethod() == KeycloakProperties.ClientAuthMethod.POST)
                ? ClientAuthenticationMethod.CLIENT_SECRET_POST
                : ClientAuthenticationMethod.CLIENT_SECRET_BASIC;
        
        ClientRegistration.Builder b = ClientRegistration
                .withRegistrationId(cc.getRegistrationId())
                .clientId(cc.getClientId())
                .clientSecret(cc.getClientSecret())
                .clientAuthenticationMethod(cam)
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri(tokenUri)
                .clientName("Keycloak S2S (" + cc.getRegistrationId() + ")");
        
        List<String> scopes = cc.getScopes();
        if (scopes != null && !scopes.isEmpty()) {
            b.scope(scopes);
        }
        return b.build();
    }
    
    private static String normalizeIssuer(String issuer) {
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalStateException("keycloak.issuer-uri or keycloak.client-credentials.token-uri must be set");
        }
        return issuer.endsWith("/") ? issuer.substring(0, issuer.length() - 1) : issuer;
    }
    
    // endregion
}
