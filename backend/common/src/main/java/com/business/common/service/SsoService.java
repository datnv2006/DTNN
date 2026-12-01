package com.business.common.service;

import com.business.common.dto.SsoLoginTicket;
import com.business.common.model.response.SsoTokenResponse;
import com.business.common.model.response.SsoUserInfoResponse;
import com.business.common.model.response.CurrentUserProfileResponse;

/**
 * Luồng đăng nhập SSO với Keycloak theo chuẩn OIDC Authorization Code (+ PKCE).
 *
 * @author system
 */
public interface SsoService {

    /**
     * Dựng URL authorize của Keycloak để FE điều hướng cả trang sang đó.
     */
    SsoLoginTicket buildLoginUrl(String redirectUri, String browserIdFromCookie);

    /**
     * Đổi authorization code lấy access/refresh token.
     */
    SsoTokenResponse exchangeCode(String code, String state, String iss, String browserIdFromCookie);

    /**
     * Làm mới access token bằng refresh token.
     */
    SsoTokenResponse refresh(String refreshToken);

    /**
     * Đăng xuất: thu hồi access token hiện tại (blacklist) và kết thúc phiên SSO trên Keycloak.
     */
    void logout(String accessToken);

    /**
     * Thông tin người dùng hiện tại, trích từ access token ĐÃ VERIFY.
     */
    SsoUserInfoResponse currentUser(String accessToken);

    /** Hồ sơ tối thiểu của người dùng hiện tại, lấy từ Bearer token đã verify. */
    CurrentUserProfileResponse currentProfile(String accessToken);
}
