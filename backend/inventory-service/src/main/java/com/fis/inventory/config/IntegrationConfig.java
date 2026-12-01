package com.fis.inventory.config;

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
 *
 * <p>Thiếu file này thì service KHÔNG khởi động được: AuthApplier là @Component nên luôn được
 * component-scan nạp, và nó bắt buộc phải có SecretResolver trong constructor. Bản sao của
 * import-service/src/main/java/com/fis/imports/config/IntegrationConfig.java — sửa một nơi
 * thì phải sửa cả 4 (xem CLAUDE.md §1b).</p>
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
