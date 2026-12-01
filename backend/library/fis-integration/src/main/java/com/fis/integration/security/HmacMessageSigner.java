package com.fis.integration.security;

import com.fis.integration.config.properties.IntegrationProperties;
import com.fis.integration.exception.IntegrationException;
import com.fis.integration.model.EndpointConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.Map;

/**
 * Ký HMAC trên body và đính chữ ký (base64) vào header cấu hình
 * ({@code integration.signing.header}, mặc định {@code X-Signature}).
 *
 * <p>Chỉ đăng ký khi {@code integration.signing.enabled=true}. Fail-safe: thiếu khóa → ném lỗi.</p>
 *
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "integration.signing", name = "enabled", havingValue = "true")
public class HmacMessageSigner implements MessageSigner {

    private final IntegrationProperties properties;

    @Override
    public Map<String, String> sign(String body, EndpointConfig cfg) {
        IntegrationProperties.Signing s = properties.getSigning();
        if (s.getSecret() == null || s.getSecret().isBlank()) {
            throw new IntegrationException("SIGNING_KEY_MISSING",
                    "Bật ký số nhưng thiếu integration.signing.secret — không gửi không ký (fail-safe).");
        }
        try {
            Mac mac = Mac.getInstance(s.getAlgorithm());
            mac.init(new SecretKeySpec(s.getSecret().getBytes(StandardCharsets.UTF_8), s.getAlgorithm()));
            byte[] raw = mac.doFinal((body == null ? "" : body).getBytes(StandardCharsets.UTF_8));
            String signature = Base64.getEncoder().encodeToString(raw);
            return Collections.singletonMap(s.getHeader(), signature);
        } catch (Exception ex) {
            throw new IntegrationException("SIGNING_FAILED", "Ký số thất bại: " + ex.getMessage(), ex);
        }
    }
}
