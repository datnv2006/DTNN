package com.fis.integration.security;

import com.fis.integration.model.EndpointConfig;

import java.util.Map;

/**
 * Ký số outbound: sinh (các) header chữ ký để đính vào request gửi bên thứ 3.
 *
 * <p>Mặc định {@link NoOpMessageSigner} (trả rỗng). Khi {@code integration.signing.enabled=true}
 * dùng {@link HmacMessageSigner}. Thiết kế fail-safe: nếu bật mà thiếu khóa → ném lỗi rõ ràng,
 * KHÔNG âm thầm gửi không ký.</p>
 *
 * @author system
 * @since 2026-07-16
 */
public interface MessageSigner {

    /**
     * @param body request body đã dựng (đã render template)
     * @param cfg  cấu hình endpoint
     * @return map header chữ ký cần thêm (rỗng = không ký)
     */
    Map<String, String> sign(String body, EndpointConfig cfg);
}
