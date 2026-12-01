package com.fis.integration.security;

import com.fis.integration.model.EndpointConfig;

/**
 * Kiểm tra chữ ký response từ bên thứ 3 (điểm cắm — extension point).
 *
 * <p>Mặc định {@link NoOpSignatureVerifier} (không kiểm tra). Service tiêu thụ có thể override
 * bằng một bean {@link SignatureVerifier} riêng khi đối tác yêu cầu xác thực response.</p>
 *
 * @author system
 * @since 2026-07-16
 */
public interface SignatureVerifier {

    /**
     * @param responseBody response thô
     * @param cfg          cấu hình endpoint
     * @throws com.fis.integration.exception.IntegrationException nếu chữ ký không hợp lệ
     */
    void verify(String responseBody, EndpointConfig cfg);
}
