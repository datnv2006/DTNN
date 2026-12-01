package com.fis.jobrunr.config;

import com.fis.integration.security.NoOpSignatureVerifier;
import com.fis.integration.security.SignatureVerifier;
import com.fis.integration.spi.SecretResolver;
import com.fis.integration.spi.impl.EncryptionSecretResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Cung cấp tường minh các bean SPI của fis-integration (khai bằng @ConditionalOnMissingBean nên đăng ký
 * không ổn định khi component-scan): {@link SecretResolver} (AuthApplier giải mã CREDENTIAL_ENC) và
 * {@link SignatureVerifier}. Thiếu file này thì service không khởi động được — AuthApplier là @Component
 * luôn được scan và bắt buộc có SecretResolver. Bản sao của IntegrationConfig ở inventory-service.
 */
@Configuration
public class IntegrationConfig {

    @Bean
    @Primary
    public SecretResolver secretResolver() {
        return new EncryptionSecretResolver();
    }

    @Bean
    @Primary
    public SignatureVerifier signatureVerifier() {
        return new NoOpSignatureVerifier();
    }
}
