package com.fis.integration.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Cấu hình endpoint đã phân giải, dùng ở runtime (POJO tách khỏi entity JPA để cache an toàn).
 * <p>KHÔNG chứa secret dạng plaintext — {@code credentialEnc} vẫn ở dạng đã lưu, chỉ giải mã
 * ngay lúc gọi (xem {@code AuthApplier}).</p>
 *
 * @author system
 * @since 2026-07-16
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EndpointConfig {

    private String code;
    private String name;
    private String baseUrl;
    private String path;
    private String httpMethod;
    private String contentType;
    private String headerTemplate;
    private String requestTemplate;
    private String responseExtract;
    private String resultCheck;
    private String authType;
    private String authUsername;
    private String apiKeyHeader;
    private String credentialEnc;
    private Integer retry;
    private Integer signingEnabled;
    private Integer idempotencyEnabled;

    public boolean isSigningEnabled() {
        return signingEnabled != null && signingEnabled == 1;
    }

    public boolean isIdempotencyEnabled() {
        return idempotencyEnabled != null && idempotencyEnabled == 1;
    }
}
