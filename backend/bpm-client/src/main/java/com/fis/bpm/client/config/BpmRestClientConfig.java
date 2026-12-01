package com.fis.bpm.client.config;

import com.fis.bpm.client.config.properties.BpmClientProperties;
import com.fis.bpm.client.constants.BpmClientBeanNames;
import com.fis.bpm.client.interceptor.ClientBasicAuthInterceptor;
import com.fis.bpm.client.util.BpmClientUtils;
import com.fis.core.constants.CoreBeanNames;
import com.fis.core.helper.RestClientHelper;
import com.fis.core.util.RestClientUtils;
import com.fis.security.interceptor.ClientCredentialsBearerAuthInterceptor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.http.client.*;
import org.springframework.lang.NonNull;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;

/**
 * Builds the RestClient used to call Camunda Engine REST service.
 *
 * @author Phuc Vu Minh
 * @since 24/09/2025
 */
@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "bpm.client", name = "rest-client-enabled", havingValue = "true", matchIfMissing = true)
public class BpmRestClientConfig {

    private final BpmClientProperties props;

    @Getter
    private final String baseUrl;

    public BpmRestClientConfig(BpmClientProperties props) {
        this.props = props;
        this.baseUrl = BpmClientUtils.normalizeBaseUrl(props);
    }

    /**
     * RestClient gọi sang bpm-service. Base URL = {@code bpm.client.base-url}.
     * <p>
     * <p>DTNN định tuyến bằng URI tĩnh (DNS docker), KHÔNG có Eureka — nên base-url luôn là URL
     * tuyệt đối. Nhánh {@code lb://} + Spring Cloud LoadBalancer của bản BCA đã gỡ; cần nhiều
     * instance thì đặt load balancer trước bpm-service, đừng kéo Spring Cloud vào lại.
     */
    @Bean(BpmClientBeanNames.BPM_REST_CLIENT)
    @DependsOn(CoreBeanNames.APPLICATION_CONTEXT_UTILS)
    public RestClient bpmRestClient(RestClient.Builder baseBuilder,
                                    ObjectProvider<RestClient> appRestClientProvider,
                                    ObjectProvider<CloseableHttpClient> httpClientProvider,
                                    ObjectProvider<ClientCredentialsBearerAuthInterceptor> bearerProvider) {
        RestClient.Builder builder;
        RestClient existing = appRestClientProvider.getIfAvailable();
        if (existing != null) {
            builder = existing.mutate().baseUrl(baseUrl);
        } else {
            CloseableHttpClient hc = httpClientProvider.getIfAvailable();
            ClientHttpRequestFactory rf = (hc != null)
                    ? apacheFactory(hc, props)
                    : jdkFactory(props);
            builder = baseBuilder.requestFactory(rf).baseUrl(baseUrl);
        }

        applyDefaultHeaders(builder, props.getDefaultHeaders());
        applyCustomInterceptors(builder, props.getInterceptors());
        applyAuth(builder, props.getAuthMode(), props.getBasic(), bearerProvider);
        applyServiceTokenFallback(builder, props, bearerProvider);
        return builder.build();
    }

    /**
     * Gắn token client-credentials vào CUỐI chuỗi khi bật {@code service-token-fallback} (chỉ với auth-mode NONE).
     * {@link ClientCredentialsBearerAuthInterceptor} chỉ gắn khi request CHƯA có Authorization, nên token người dùng do
     * {@code ClientTokenRelayInterceptor} chuyển tiếp (đứng trước) luôn được ưu tiên. Gắn SAU {@code applyAuth} vì
     * bước đó gỡ mọi interceptor auth (theo tên lớp chứa "bearer").
     */
    static void applyServiceTokenFallback(RestClient.Builder builder, BpmClientProperties p,
                                          ObjectProvider<ClientCredentialsBearerAuthInterceptor> bearerProvider) {
        if (!p.isServiceTokenFallback() || p.getAuthMode() != BpmClientProperties.AuthMode.NONE) {
            return;
        }
        ClientCredentialsBearerAuthInterceptor fallback = bearerProvider.getIfAvailable();
        if (fallback == null) {
            log.warn("bpm.client.service-token-fallback=true nhung khong co ClientCredentialsBearerAuthInterceptor "
                    + "(keycloak.client-credentials.enabled=false?) — goi bpm khong token van bi 401");
            return;
        }
        builder.requestInterceptors(list -> {
            if (!RestClientUtils.containsClass(list, fallback.getClass())) {
                list.add(fallback);
            }
        });
    }

    @DependsOn(BpmClientBeanNames.BPM_REST_CLIENT)
    @Bean(BpmClientBeanNames.BPM_REST_CLIENT_HELPER)
    public RestClientHelper bpmRestClientHelper(@Qualifier(BpmClientBeanNames.BPM_REST_CLIENT) RestClient bpmRestClient) {
        return new RestClientHelper(bpmRestClient);
    }

    // region Public

    /**
     * Ghép {@code bpm.client.base-url} với đường dẫn facade của bpm-service.
     *
     * @param path đường dẫn tương đối, vd {@code /bpm/read/instances}
     * @return URL tuyệt đối (baseUrl + path)
     */
    public String buildBaseUrl(@NonNull String path) {
        if (!StringUtils.hasText(path)) {
            throw new IllegalArgumentException("Path must not be empty");
        }
        return BpmClientUtils.join(props.getBaseUrl(), path);
    }

    // endregion

    // region Helpers

    private static void applyDefaultHeaders(RestClient.Builder builder, Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return;
        }
        builder.defaultHeaders(h -> {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                h.set(e.getKey(), e.getValue());
            }
        });
    }

    private static void applyAuth(RestClient.Builder builder,
                                  BpmClientProperties.AuthMode mode,
                                  BpmClientProperties.Basic basic,
                                  ObjectProvider<ClientCredentialsBearerAuthInterceptor> bearerProvider) {
        builder.requestInterceptors(list -> {
            BpmClientUtils.removeAuthIfPresent(list); // Avoid duplicates if bean rebuilt
            if (mode == BpmClientProperties.AuthMode.BASIC) {
                if (basic == null || !StringUtils.hasText(basic.getUsername())) {
                    throw new IllegalStateException("BASIC auth requires bpm.client.basic.username/password");
                }
                list.add(new ClientBasicAuthInterceptor(basic.getUsername(), basic.getPassword()));
            } else if (mode == BpmClientProperties.AuthMode.BEARER) {
                ClientCredentialsBearerAuthInterceptor bearer = bearerProvider.getIfAvailable();
                if (bearer != null) {
                    list.add(bearer);
                } else {
                    log.warn("AuthMode=BEARER but ClientCredentialsBearerAuthInterceptor not available. " +
                            "Enable keycloak.client-credentials.enabled=true.");
                }
            }
        });
    }

    private static void applyCustomInterceptors(RestClient.Builder builder, List<String> interceptors) {
        if (interceptors == null || interceptors.isEmpty()) {
            return;
        }
        builder.requestInterceptors(chain -> {
            for (String fqcn : interceptors) {
                Object bean = RestClientUtils.tryCreate(fqcn);
                ClientHttpRequestInterceptor interceptor = RestClientUtils.asRequestInterceptor(bean);
                // Skip unresolved interceptors and avoid duplicates by class name
                if (interceptor != null && !RestClientUtils.containsClass(chain, interceptor.getClass())) {
                    chain.add(interceptor);
                }
            }
        });
    }

    /**
     * Dùng HttpClient chung của fis-core. Connect timeout KHÔNG đặt ở đây: Spring 6.2 đã bỏ
     * {@code HttpComponentsClientHttpRequestFactory#setConnectTimeout} (forRemoval) — với HttpClient 5 nó
     * thuộc {@code ConnectionConfig} của pool, đã cấu hình bằng {@code http-client.connect-timeout}
     * trong {@code HttpClientConfig} (mặc định 5s, bằng {@code bpm.client.connect-timeout} các service đang khai).
     * {@code bpm.client.connect-timeout} chỉ còn tác dụng ở nhánh {@link #jdkFactory}.
     */
    private static ClientHttpRequestFactory apacheFactory(@NonNull CloseableHttpClient httpClient,
                                                          @NonNull BpmClientProperties p) {
        HttpComponentsClientHttpRequestFactory base = new HttpComponentsClientHttpRequestFactory(httpClient);
        base.setReadTimeout((int) p.getReadTimeout().toMillis());
        return p.isBufferingEnabled() ? new BufferingClientHttpRequestFactory(base) : base;
    }

    private static ClientHttpRequestFactory jdkFactory(@NonNull BpmClientProperties p) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(p.getConnectTimeout())
                .build();
        JdkClientHttpRequestFactory base = new JdkClientHttpRequestFactory(httpClient);
        base.setReadTimeout(p.getReadTimeout());
        return p.isBufferingEnabled() ? new BufferingClientHttpRequestFactory(base) : base;
    }

    // endregion
}
