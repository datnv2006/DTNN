package com.fis.report.config;

import com.fis.integration.security.NoOpSignatureVerifier;
import com.fis.integration.security.SignatureVerifier;
import com.fis.integration.spi.SecretResolver;
import com.fis.integration.spi.impl.EncryptionSecretResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Bean SPI mặc định của fis-integration (kéo vào qua fis-approval — API ký số là 1 dòng {@code ITG_ENDPOINT}) mà thư
 * viện khai bằng {@code @ConditionalOnMissingBean} trên {@code @Component} — đăng ký không ổn định khi component-scan,
 * thiếu thì {@code AuthApplier}/{@code IntegrationServiceImpl} không dựng được và service không khởi động. Cùng mẫu
 * với category-service / config-engine-service.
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
