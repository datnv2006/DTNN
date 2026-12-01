package com.business.common.config;

import lombok.Data;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Cấu hình luồng đăng nhập SSO (OIDC Authorization Code + PKCE) với Keycloak.
 *
 * @author system
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "sso")
@ConditionalOnProperty(prefix = "sso.api", name = "enabled", havingValue = "true")
public class SsoProperties {

    /** Bật/tắt bộ endpoint SSO. Chỉ được bật ở ĐÚNG MỘT service — xem {@code SsoController}. */
    private Api api = new Api();

    /**
     * Danh sách {@code redirect_uri} được phép.
     */
    private List<String> allowedRedirectUris = new ArrayList<>();

    /** Dùng khi FE gọi {@code /auth/sso/login} mà không kèm {@code redirectUri}. */
    private String defaultRedirectUri;

    /** Scope xin ở bước authorize. {@code openid} là bắt buộc để Keycloak trả {@code id_token}. */
    private String scope = "openid profile email";

    /**
     * Hạn sống của bản ghi {@code state} trong Redis.
     */
    private Duration stateTtl = Duration.ofMinutes(5);

    /**
     * Bật PKCE (S256). Nên để bật kể cả với client confidential — chặn được kiểu tấn công tráo
     */
    private boolean pkceEnabled = true;

    /** Tiền tố key Redis lưu {@code state}. Đổi giá trị này là mọi phiên đang đăng nhập dở bị mất. */
    private String stateKeyPrefix = "sso::state::";

    /**
     * Gọi Keycloak Admin REST để kết thúc phiên SSO khi logout.
     */
    private boolean backchannelLogoutEnabled = true;

    /** Cookie định danh trình duyệt, dùng để ràng buộc lần đăng nhập với đúng trình duyệt. */
    private BrowserCookie browserCookie = new BrowserCookie();

    /**
     * Verify {@code id_token} (chữ ký + {@code nonce}) ở bước đổi code.
     */
    private boolean verifyIdToken = true;

    /**
     * Hạn giữ bản ghi "phiên này đã đăng xuất" trong blacklist.
     */
    private Duration sessionBlacklistTtl = Duration.ofHours(12);

    @Data
    public static class Api {
        private boolean enabled = false;
    }

    /**
     * Cookie định danh trình duyệt.
     */
    @Data
    public static class BrowserCookie {

        private String name = "SSO_BID";

        /**
         * Đặt cờ {@code Secure}. PHẢI bật ở môi trường HTTPS; để {@code false} ở dev vì cookie
         */
        private boolean secure = false;

        /**
         * {@code SameSite}. Phải là {@code Lax} chứ không phải {@code Strict}: trình duyệt quay
         * về từ Keycloak là điều hướng cross-site, {@code Strict} sẽ không gửi cookie kèm request
         * đó.
         */
        private String sameSite = "Lax";

        /**
         * Hạn sống của cookie. Dài hơn {@code state-ttl} nhiều lần là có chủ ý: mã này không phải
         * bí mật một lần, nó chỉ nói "vẫn là trình duyệt đó". Ngắn quá thì người dùng đăng nhập
         * lại sau vài giờ lại bị coi là trình duyệt mới (vẫn vào được, chỉ là mất tác dụng ràng
         * buộc).
         */
        private Duration ttl = Duration.ofHours(12);
    }
}
