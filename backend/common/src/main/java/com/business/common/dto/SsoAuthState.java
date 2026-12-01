package com.business.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Bản ghi tạm giữa hai chặng của luồng authorization code, lưu trong Redis theo khoá
 *
 * @author system
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SsoAuthState implements Serializable {
    /**
     * Serial version UID.
     */
    private static final long serialVersionUID = 2L;

    /**
     * Redirect URI đã gửi Keycloak ở bước authorize.
     */
    private String redirectUri;

    /**
     * Bí mật PKCE. Null khi PKCE không được bật.
     */
    private String codeVerifier;

    /**
     * Chống phát lại id_token. Được ĐỐI CHIẾU thật ở bước đổi code
     */
    private String nonce;

    /**
     * Mã trình duyệt đã khởi tạo lần đăng nhập này, đọc từ cookie {sso.browser-cookie.name}.
     * 
     */
    private String browserId;
}
