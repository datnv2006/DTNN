package com.fis.integration.spi.impl;

import com.fis.core.util.EncryptionUtils;
import com.fis.core.util.VersionedStringEncryptor;
import com.fis.integration.spi.SecretResolver;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * Bản mặc định của {@link SecretResolver}: giá trị bọc {@code ENC(...)} sẽ được giải mã bằng
 * Jasypt AES-256 ({@link EncryptionUtils#decryptAdvanced(String)}, có hoặc không tiền tố {@code v2:});
 * ngược lại coi là plaintext.
 *
 * <p>Chỉ đăng ký khi service tiêu thụ chưa cung cấp {@link SecretResolver} riêng
 * ({@code @ConditionalOnMissingBean}).</p>
 *
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Component
@ConditionalOnMissingBean(SecretResolver.class)
public class EncryptionSecretResolver implements SecretResolver {

    @Override
    public String resolve(String stored) {
        if (stored == null || stored.isBlank()) {
            return null;
        }
        String trimmed = stored.trim();
        if (trimmed.startsWith("ENC(") && trimmed.endsWith(")")) {
            String inner = trimmed.substring(4, trimmed.length() - 1);
            // Chấp nhận cả dạng ENC(v2:...) của file cấu hình (cùng thuật toán AES-256, chỉ thêm tiền tố).
            if (inner.startsWith(VersionedStringEncryptor.V2_PREFIX)) {
                inner = inner.substring(VersionedStringEncryptor.V2_PREFIX.length());
            }
            try {
                return EncryptionUtils.decryptAdvanced(inner);
            } catch (Exception ex) {
                log.error("Không giải mã được secret ENC(...): {}", ex.getMessage());
                throw new IllegalStateException("Không giải mã được secret cấu hình", ex);
            }
        }
        // Không bọc ENC(...) → coi là plaintext (tiện cho môi trường DEV).
        return trimmed;
    }
}
