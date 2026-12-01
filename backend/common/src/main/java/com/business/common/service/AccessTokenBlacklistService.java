package com.business.common.service;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Thu hồi access token trước khi nó hết hạn tự nhiên.
 * @author Phuc Vu Minh
 * @since 11/12/2025
 */
public interface AccessTokenBlacklistService {

    /** Thu hồi token đang nằm trong SecurityContext. Đòi resource server đã cài (có JWT). */
    void blacklistCurrentAccessToken();

    /**
     * Thu hồi một token ĐÃ ĐƯỢC VERIFY, không phụ thuộc SecurityContext.
     */
    void blacklist(Jwt jwt);

    /**
     * Token có nằm trong blacklist không.
     */
    boolean isBlacklisted(String tokenId);

    /**
     * Thu hồi cả PHIÊN, không chỉ một token.
     */
    void blacklistSession(String sessionId, java.time.Duration ttl);

    /** Phiên có bị đăng xuất chưa. */
    boolean isSessionBlacklisted(String sessionId);
}
