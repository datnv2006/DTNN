package com.fis.core.config.http;

import com.fis.common.util.ValidationUtils;
import com.fis.core.config.properties.RestClientProperties;
import com.fis.core.constants.CoreBeanNames;
import com.fis.core.helper.RestClientHelper;
import com.fis.core.util.RestClientUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.*;
import org.springframework.lang.NonNull;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResponseErrorHandler;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 18/08/2025
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "rest.client", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RestClientConfig {
    
    private final RestClientProperties restClientProperties;
    
    @Primary
    @Bean(CoreBeanNames.REST_CLIENT)
    @DependsOn(CoreBeanNames.APPLICATION_CONTEXT_UTILS)
    public RestClient restClient(RestClient.Builder baseBuilder,
                                 ObjectProvider<CloseableHttpClient> httpClientProvider) {
        CloseableHttpClient httpClient = httpClientProvider.getIfAvailable();
        ClientHttpRequestFactory factory = (httpClient != null)
                ? buildApacheFactory(httpClient, restClientProperties.isBufferingEnabled())
                : buildJdkFactory(restClientProperties.isBufferingEnabled());
        RestClient.Builder builder = configureBuilder(baseBuilder, factory);
        
        applyDefaultHeaders(builder, restClientProperties.getDefaultHeaders());
        addInterceptors(builder, restClientProperties.getInterceptors());
        applyDefaultStatusHandler(builder, restClientProperties.getDefaultStatusHandlerClass());
        
        return builder.build();
    }
    
    @Primary
    @DependsOn(CoreBeanNames.REST_CLIENT)
    @Bean(CoreBeanNames.REST_CLIENT_HELPER)
    public RestClientHelper restClientHelper(@Qualifier(CoreBeanNames.REST_CLIENT) RestClient restClient) {
        return new RestClientHelper(restClient);
    }
    
    // region Helpers
    
    private static ClientHttpRequestFactory buildApacheFactory(CloseableHttpClient httpClient, boolean buffering) {
        HttpComponentsClientHttpRequestFactory base = new HttpComponentsClientHttpRequestFactory(httpClient);
        return buffering ? new BufferingClientHttpRequestFactory(base) : base;
    }
    
    private static ClientHttpRequestFactory buildJdkFactory(boolean buffering) {
        JdkClientHttpRequestFactory base = new JdkClientHttpRequestFactory();
        return buffering ? new BufferingClientHttpRequestFactory(base) : base;
    }
    
    private static RestClient.Builder configureBuilder(RestClient.Builder base, ClientHttpRequestFactory factory) {
        return base.requestFactory(factory);
    }
    
    private static void applyDefaultHeaders(RestClient.Builder builder, Map<String, String> defaults) {
        if (defaults != null && !defaults.isEmpty()) {
            builder.defaultHeaders(headers -> setHeaders(headers, defaults));
        }
    }
    
    private static void setHeaders(@NonNull HttpHeaders headers, @NonNull Map<String, String> map) {
        for (Map.Entry<String, String> e : map.entrySet()) {
            headers.set(e.getKey(), e.getValue());
        }
    }
    
    private static void addInterceptors(RestClient.Builder builder, List<String> interceptors) {
        builder.requestInterceptors(chain -> {
            if (!ValidationUtils.isNullOrEmpty(interceptors)) {
                for (String fqcn : interceptors) {
                    addInterceptorIfAbsent(chain, fqcn);
                }
            }
        });
    }

    private static void addInterceptorIfAbsent(List<ClientHttpRequestInterceptor> chain, String fqcn) {
        Object obj = RestClientUtils.tryCreate(fqcn);
        ClientHttpRequestInterceptor ri = RestClientUtils.asRequestInterceptor(obj);
        if (ri == null) {
            return;
        }

        if (RestClientUtils.containsClass(chain, ri.getClass())) {
            log.debug("Skip adding duplicate interceptor: {}", ri.getClass().getName());
            return;
        }

        chain.add(ri);
    }

    private static void applyDefaultStatusHandler(RestClient.Builder builder, String handlerClass) {
        if (!StringUtils.hasText(handlerClass)) {
            return;
        }
        
        Object obj = RestClientUtils.tryCreate(handlerClass);
        ResponseErrorHandler handler = asDefaultStatusHandler(obj);
        if (handler != null) {
            builder.defaultStatusHandler(handler);
        }
    }
    
    private static ResponseErrorHandler asDefaultStatusHandler(Object obj) {
        return (obj instanceof ResponseErrorHandler handler) ? handler : null;
    }
    
    // endregion
}
