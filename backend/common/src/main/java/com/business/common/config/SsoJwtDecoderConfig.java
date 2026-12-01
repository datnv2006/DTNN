package com.business.common.config;

import com.business.common.service.AccessTokenBlacklistService;
import com.fis.security.config.properties.KeycloakProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.util.StringUtils;

import static com.business.common.constants.SsoConstants.Claim;

/**
 * {@link JwtDecoder} riêng cho luồng SSO — verify CHỮ KÝ token trước khi đọc claim.
 *
 * @author system
 */
@Slf4j
@Configuration
@ConditionalOnProperty(prefix = "sso.api", name = "enabled", havingValue = "true")
public class SsoJwtDecoderConfig {

    @Bean(name = "ssoJwtDecoder")
    public JwtDecoder ssoJwtDecoder(KeycloakProperties keycloakProperties,
                                    AccessTokenBlacklistService blacklistService) {
        String issuer = keycloakProperties.getIssuerUri();
        if (!StringUtils.hasText(issuer)) {
            throw new IllegalStateException("keycloak.issuer-uri bắt buộc phải khai khi bật sso.api.enabled");
        }

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withIssuerLocation(issuer).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(keycloakProperties.getClockSkew()),
                new JwtIssuerValidator(issuer),
                blacklistValidator(blacklistService)));

        log.info("Khởi tạo JwtDecoder cho luồng SSO — issuer={}, clockSkew={}",
                issuer, keycloakProperties.getClockSkew());
        return decoder;
    }

    /**
     * Decoder dùng RIÊNG cho logout: kiểm chữ ký và {@code iss}, <b>bỏ kiểm {@code exp}</b>.
     *
     * <p><b>Vì sao cần:</b> access token của realm này sống 300 giây (đo trên token thật
     * 2026-09-03). Dùng decoder thường thì người dùng ngồi quá 5 phút rồi bấm Đăng xuất là
     * {@code logout()} nhận {@code Optional.empty()} và <b>thoát ngay</b>: không thu hồi phiên,
     * không gọi Keycloak, mà FE vẫn nhận 200 "Đăng xuất thành công". Tức là đăng xuất KHÔNG
     * đăng xuất — và đó là đường đi mặc định, không phải trường hợp biên.</p>
     *
     * <p>Một token hết hạn nhưng chữ ký đúng vẫn là bằng chứng danh tính tin được; chỉ có quyền
     * gọi API là mất. Chuẩn OIDC cũng theo hướng này: {@code id_token_hint} của RP-initiated
     * logout được phép đã hết hạn.</p>
     *
     * <p><b>Đánh đổi:</b> ai giữ được một token CŨ có chữ ký đúng của người khác thì ép đăng xuất
     * được phiên ghi trong token đó. Để có token đó thì đã phải từng cầm token của người ta, và
     * hậu quả chỉ là bị đăng xuất — không phải chiếm quyền. Đổi lại là logout hoạt động thật.</p>
     */
    @Bean(name = "ssoLogoutJwtDecoder")
    public JwtDecoder ssoLogoutJwtDecoder(KeycloakProperties keycloakProperties) {
        String issuer = keycloakProperties.getIssuerUri();
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withIssuerLocation(issuer).build();
        // KHÔNG có JwtTimestampValidator. KHÔNG có blacklist: đang chuẩn bị đưa VÀO blacklist,
        // chặn ở đây thì lượt logout thứ hai của cùng phiên không làm gì được nữa.
        decoder.setJwtValidator(new JwtIssuerValidator(issuer));
        return decoder;
    }

    /**
     * Từ chối token đã bị đưa vào blacklist khi logout.
     *
     * <p>Đây là ĐIỂM ĐỌC đầu tiên của {@code jwt::bl::*}: trước đó
     * {@code AccessTokenBlacklistServiceImpl} chỉ GHI, không ai đọc, nên blacklist không có tác
     * dụng thực tế nào.</p>
     *
     * <p>⚠ Phạm vi: validator này chỉ nằm trên decoder của luồng SSO, tức chỉ chặn được ở
     * {@code /auth/sso/me} và {@code /api/v1/users/logout}. Muốn chặn trên MỌI API nghiệp vụ thì
     * phải cài cùng validator vào decoder của resource server ở {@code fis-security} — việc đó
     * kéo theo quyết định bật {@code require-authentication}.</p>
     */
    private OAuth2TokenValidator<Jwt> blacklistValidator(AccessTokenBlacklistService blacklistService) {
        return jwt -> {
            String tokenId = jwt.getClaimAsString(Claim.JTI);
            if (StringUtils.hasText(tokenId) && blacklistService.isBlacklisted(tokenId)) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error(
                        "invalid_token", "Token đã bị thu hồi khi đăng xuất", null));
            }
            // Chặn theo PHIÊN: access token sinh ra từ lượt refresh sau khi đã đăng xuất mang
            // jti MỚI nên lọt qua nhánh trên, nhưng mang CÙNG sid nên bị nhánh này chặn.
            String sid = jwt.getClaimAsString(Claim.SID);
            String sessionId = StringUtils.hasText(sid) ? sid : jwt.getClaimAsString(Claim.SESSION_STATE);
            if (StringUtils.hasText(sessionId) && blacklistService.isSessionBlacklisted(sessionId)) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error(
                        "invalid_token", "Phiên đăng nhập đã bị đăng xuất", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
    }
}
