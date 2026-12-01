package com.business.common.config;

import com.fis.security.config.properties.KeycloakProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * {@link RestClient} dùng riêng cho luồng SSO gọi sang Keycloak.
 *
 * @author system
 */
@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "sso.api", name = "enabled", havingValue = "true")
public class KeycloakSsoClientConfig {

    @Bean(name = "keycloakSsoRestClient")
    public RestClient keycloakSsoRestClient(KeycloakProperties keycloakProperties) {
        KeycloakProperties.ClientCredentials cc = keycloakProperties.getClientCredentials();

        // Dùng lại timeout đã khai cho client-credentials thay vì thêm cặp property mới:
        // cùng một Keycloak, cùng đặc tính mạng.
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(cc.getConnectTimeout());
        factory.setReadTimeout(cc.getReadTimeout());

        log.info("Khởi tạo RestClient cho luồng SSO Keycloak (connect={}, read={}, KHÔNG gắn logbook)",
                cc.getConnectTimeout(), cc.getReadTimeout());

        return RestClient.builder().requestFactory(factory).build();
    }
}
