package com.fis.configengine.config;

import com.fis.integration.security.NoOpSignatureVerifier;
import com.fis.integration.security.SignatureVerifier;
import com.fis.integration.spi.SecretResolver;
import com.fis.integration.spi.impl.EncryptionSecretResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Cung cấp tường minh các bean SPI mặc định của fis-integration mà bản thư viện khai báo
 * bằng @ConditionalOnMissingBean (đăng ký không ổn định khi component-scan): {@link SecretResolver}
 * (AuthApplier) và {@link SignatureVerifier} (IntegrationServiceImpl). @Primary để tránh nhập nhằng.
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
