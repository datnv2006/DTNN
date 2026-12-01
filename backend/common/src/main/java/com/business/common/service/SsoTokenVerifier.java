package com.business.common.service;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Optional;

/**
 * Verify token do Keycloak phát — chữ ký, iss, exp và blacklist.
 *
 * @author system
 */
public interface SsoTokenVerifier {

    /**
     * Verify access token, thất bại là ném lỗi.
     */
    Jwt verifyAccessToken(String token);

    /**
     * Verify access token, thất bại là trả Optional.empty().
     */
    Optional<Jwt> tryVerifyAccessToken(String token);

    /**
     * Verify token cho mục đích ĐĂNG XUẤT — kiểm chữ ký và iss, chấp nhận token đã hết
     * hạn.
     */
    Optional<Jwt> tryVerifyForLogout(String token);

    /**
     * Verify id_token và đối chiếu nonce với giá trị đã phát ở bước authorize.
     */
    void verifyIdTokenNonce(String idToken, String expectedNonce);
}
