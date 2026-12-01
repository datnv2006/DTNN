package com.fis.notify.config;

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
 * thì phải sửa cả 5 (xem CLAUDE.md §1b).

 * <p>notify-service dùng fis-integration làm đường gọi SMS: mỗi nhà cung cấp (FPT/Viettel) là
 * MỘT dòng ITG_ENDPOINT, không viết HTTP client riêng. {@code EncryptionSecretResolver} giải
 * {@code ITG_ENDPOINT.CREDENTIAL_ENC} nên credential SMS không nằm ở dạng thô trong DB.</p>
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
