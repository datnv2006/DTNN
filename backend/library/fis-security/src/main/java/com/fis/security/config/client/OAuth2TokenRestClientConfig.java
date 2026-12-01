package com.fis.security.config.client;

import com.fis.core.constants.CoreBeanNames;
import com.fis.core.util.RestClientUtils;
import com.fis.security.config.properties.KeycloakProperties;
import com.fis.security.interceptor.ClientCredentialsBearerAuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.*;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.lang.NonNull;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

/**
 * Builds a RestClient for OAuth2 token endpoint:<br>
 * - If an application RestClient bean exists => clone via mutate() and remove bearer-injecting interceptor.<br>
 * - Otherwise => build a new RestClient with timeouts from KeycloakProperties.<br>
 * <p>
 * Keep it interceptor-neutral (no Bearer) to avoid loops when obtaining tokens.
 *
 * @author Phuc Vu Minh
 * @since 24/09/2025
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "keycloak.client-credentials", name = "enabled", havingValue = "true")
public class OAuth2TokenRestClientConfig {
    
    private final KeycloakProperties keycloakProperties;
    
    /**
     * Create a token-dedicated RestClient.
     *
     * @param baseBuilder           Spring's base RestClient builder
     * @param appRestClientProvider optional existing RestClient from your RestClientConfig
     * @param httpClientProvider    optional Apache HC client (if you use it)
     * @return RestClient without ClientCredentialsBearerAuthInterceptor
     */
    @Bean(name = "oauth2TokenRestClient")
    @DependsOn(CoreBeanNames.APPLICATION_CONTEXT_UTILS)
    public RestClient oauth2TokenRestClient(RestClient.Builder baseBuilder,
                                            @Qualifier(CoreBeanNames.REST_CLIENT) ObjectProvider<RestClient> appRestClientProvider,
                                            ObjectProvider<CloseableHttpClient> httpClientProvider) {
        RestClient.Builder builder;
        RestClient existing = appRestClientProvider.getIfAvailable();
        if (existing != null) {
            builder = existing.mutate();
        } else {
            CloseableHttpClient apache = httpClientProvider.getIfAvailable();
            ClientHttpRequestFactory rf = selectFactory(apache, keycloakProperties);
            builder = baseBuilder.requestFactory(rf);
        }
        
        builder.messageConverters(OAuth2TokenRestClientConfig::ensureOAuth2Converters);
        
        // Apply default headers and configure interceptors from properties
        KeycloakProperties.ClientCredentials cc = keycloakProperties.getClientCredentials();
        applyDefaultHeaders(builder, cc.getDefaultHeaders());
        builder.requestInterceptors(chain -> configureInterceptors(chain, cc.getInterceptors()));
        
        return builder.build();
    }
    
    // region Helpers
    
    private static void configureInterceptors(@NonNull List<ClientHttpRequestInterceptor> chain,
                                              List<String> toAdd) {
        removeBearerAuthInterceptor(chain);
        
        if (CollectionUtils.isEmpty(toAdd)) {
            return;
        }
        
        for (String fqcn : toAdd) {
            addInterceptorIfAllowed(chain, fqcn);
        }
    }

    private static void addInterceptorIfAllowed(List<ClientHttpRequestInterceptor> chain, String fqcn) {
        Object obj = RestClientUtils.tryCreate(fqcn);
        ClientHttpRequestInterceptor interceptor = RestClientUtils.asRequestInterceptor(obj);
        if (interceptor == null) {
            return;
        }

        // Skip BearerAuth interceptor explicitly; avoid duplicates by class name
        if (ClientCredentialsBearerAuthInterceptor.class.isAssignableFrom(interceptor.getClass())
                || RestClientUtils.containsClass(chain, interceptor.getClass())) {
            return;
        }

        chain.add(interceptor);
    }

    private static void applyDefaultHeaders(RestClient.Builder builder, Map<String, String> defaults) {
        if (defaults != null && !defaults.isEmpty()) {
            builder.defaultHeaders(h -> setHeaders(h, defaults));
        }
    }
    
    private static void setHeaders(@NonNull HttpHeaders headers, @NonNull Map<String, String> map) {
        for (Map.Entry<String, String> e : map.entrySet()) {
            headers.set(e.getKey(), e.getValue());
        }
    }
    
    private static void removeBearerAuthInterceptor(@NonNull List<ClientHttpRequestInterceptor> list) {
        list.removeIf(ClientCredentialsBearerAuthInterceptor.class::isInstance);
    }
    
    /**
     * Ensure the converters required by the OAuth2 token client are present:
     * - {@link FormHttpMessageConverter} for form-encoded requests.
     * - {@link OAuth2AccessTokenResponseHttpMessageConverter} for parsing token responses.
     */
    private static void ensureOAuth2Converters(@NonNull List<HttpMessageConverter<?>> list) {
        boolean hasForm = false;
        boolean hasToken = false;
        
        for (HttpMessageConverter<?> c : list) {
            if (c instanceof FormHttpMessageConverter) {
                hasForm = true;
            } else if (c instanceof OAuth2AccessTokenResponseHttpMessageConverter) {
                hasToken = true;
            }
            if (hasForm && hasToken) {
                break;
            }
        }
        
        if (!hasForm) {
            list.add(0, new FormHttpMessageConverter());
        }
        if (!hasToken) {
            // Put near the front so it wins over generic JSON converters
            int idx = Math.min(1, list.size());
            list.add(idx, new OAuth2AccessTokenResponseHttpMessageConverter());
        }
    }
    
    private static ClientHttpRequestFactory selectFactory(CloseableHttpClient httpClient,
                                                          @NonNull KeycloakProperties props) {
        if (httpClient != null) {
            return apacheFactory(httpClient, props);
        }
        
        return jdkFactory(props);
    }
    
    // Connect timeout riêng của Keycloak đặt ở factory; API thay thế (ConnectionConfig của connection manager) sẽ đổi
    // timeout của pool HttpClient DÙNG CHUNG (fis-core HttpClientConfig) — phải xử lý trước khi lên Spring 7.
    @SuppressWarnings("java:S5738")
    private static ClientHttpRequestFactory apacheFactory(@NonNull CloseableHttpClient httpClient,
                                                          @NonNull KeycloakProperties props) {
        KeycloakProperties.ClientCredentials clientProps = props.getClientCredentials();
        
        HttpComponentsClientHttpRequestFactory base = new HttpComponentsClientHttpRequestFactory(httpClient);
        base.setConnectTimeout((int) clientProps.getConnectTimeout().toMillis());
        base.setReadTimeout((int) clientProps.getReadTimeout().toMillis());
        return clientProps.isBufferingEnabled() ? new BufferingClientHttpRequestFactory(base) : base;
    }
    
    private static ClientHttpRequestFactory jdkFactory(@NonNull KeycloakProperties props) {
        KeycloakProperties.ClientCredentials clientProps = props.getClientCredentials();
        
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(clientProps.getConnectTimeout())
                .build();
        
        JdkClientHttpRequestFactory base = new JdkClientHttpRequestFactory(httpClient);
        base.setReadTimeout(clientProps.getReadTimeout());
        
        return clientProps.isBufferingEnabled() ? new BufferingClientHttpRequestFactory(base) : base;
    }
    
    // endregion
}
