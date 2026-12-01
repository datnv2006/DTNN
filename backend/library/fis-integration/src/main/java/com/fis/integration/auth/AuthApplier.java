package com.fis.integration.auth;

import com.fis.integration.constants.AuthType;
import com.fis.integration.model.EndpointConfig;
import com.fis.integration.spi.SecretResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Map;

/**
 * Dựng {@link HttpHeaders} cho lời gọi bên thứ 3: header động + Content-Type + xác thực.
 * Secret được giải mã ngay tại đây (không lưu plaintext ở nơi khác).
 *
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthApplier {

    private final SecretResolver secretResolver;

    /**
     * @param renderedHeaders header động đã render từ template
     * @param signatureHeaders header chữ ký (nếu có)
     * @param cfg              cấu hình endpoint
     * @return HttpHeaders sẵn sàng gọi
     */
    public HttpHeaders apply(Map<String, String> renderedHeaders,
                             Map<String, String> signatureHeaders,
                             EndpointConfig cfg) {
        HttpHeaders headers = new HttpHeaders();

        if (renderedHeaders != null) {
            renderedHeaders.forEach(headers::add);
        }
        if (signatureHeaders != null) {
            signatureHeaders.forEach(headers::add);
        }

        if (StringUtils.hasText(cfg.getContentType()) && headers.getContentType() == null) {
            headers.setContentType(MediaType.parseMediaType(cfg.getContentType()));
        }

        AuthType authType = AuthType.fromString(cfg.getAuthType());
        switch (authType) {
            case BASIC -> {
                String password = secretResolver.resolve(cfg.getCredentialEnc());
                headers.setBasicAuth(
                        cfg.getAuthUsername() == null ? "" : cfg.getAuthUsername(),
                        password == null ? "" : password);
            }
            case BEARER -> {
                String token = secretResolver.resolve(cfg.getCredentialEnc());
                if (StringUtils.hasText(token)) {
                    headers.setBearerAuth(token);
                }
            }
            case API_KEY -> {
                String key = secretResolver.resolve(cfg.getCredentialEnc());
                if (StringUtils.hasText(cfg.getApiKeyHeader()) && StringUtils.hasText(key)) {
                    headers.add(cfg.getApiKeyHeader(), key);
                }
            }
            default -> {
                // NONE — không thêm gì
            }
        }
        return headers;
    }
}
