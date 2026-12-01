package com.fis.integration.security;

import com.fis.integration.model.EndpointConfig;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * Bản mặc định: không kiểm tra chữ ký response. Chỉ đăng ký khi service chưa cung cấp
 * {@link SignatureVerifier} riêng.
 *
 * @author system
 * @since 2026-07-16
 */
@Component
@ConditionalOnMissingBean(SignatureVerifier.class)
public class NoOpSignatureVerifier implements SignatureVerifier {

    @Override
    public void verify(String responseBody, EndpointConfig cfg) {
        // no-op
    }
}
