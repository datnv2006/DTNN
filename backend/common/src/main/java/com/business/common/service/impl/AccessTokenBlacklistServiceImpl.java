package com.business.common.service.impl;

import com.business.common.service.AccessTokenBlacklistService;
import com.fis.cache.helper.RedisHelper;
import com.fis.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;

import static com.business.common.constants.SsoConstants.Claim;

/**
 * @author Phuc Vu Minh
 * @since 11/12/2025
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AccessTokenBlacklistServiceImpl implements AccessTokenBlacklistService {
    
    private static final String REDIS_KEY_PREFIX = "jwt::bl::";
    private static final String SESSION_KEY_PREFIX = "jwt::bl::sid::";
    
    private final RedisHelper redisHelper;
    
    @Override
    public void blacklistCurrentAccessToken() {
        Duration ttl = getDuration();
        
        String tokenId = SecurityUtils.getJwtId();
        if (tokenId == null || tokenId.isBlank()) {
            tokenId = SecurityUtils.getTokenString();
        }
        
        if (tokenId == null || tokenId.isBlank()) {
            throw new IllegalStateException("Cannot resolve token identifier.");
        }
        
        redisHelper.set(REDIS_KEY_PREFIX + tokenId, Boolean.TRUE, ttl);
    }
    
    @Override
    public void blacklist(Jwt jwt) {
        if (jwt == null) {
            return;
        }
        String tokenId = jwt.getClaimAsString(Claim.JTI);
        if (!StringUtils.hasText(tokenId)) {
            log.warn("Access token không có claim 'jti' — không thu hồi được, token vẫn sống tới exp");
            return;
        }
        
        Instant expiresAt = jwt.getExpiresAt();
        if (expiresAt == null) {
            log.warn("Access token không có claim 'exp' — không suy được TTL, bỏ qua thu hồi jti={}", tokenId);
            return;
        }
        
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        if (ttl.isZero() || ttl.isNegative()) {
            return;
        }
        
        redisHelper.set(REDIS_KEY_PREFIX + tokenId, Boolean.TRUE, ttl);
        log.info("Đã thu hồi access token jti={} (còn hiệu lực {}s)", tokenId, ttl.toSeconds());
    }
    
    @Override
    public void blacklistSession(String sessionId, Duration ttl) {
        if (!StringUtils.hasText(sessionId) || ttl == null || ttl.isZero() || ttl.isNegative()) {
            return;
        }
        redisHelper.set(SESSION_KEY_PREFIX + sessionId, Boolean.TRUE, ttl);
        log.info("Đã thu hồi phiên SSO sid={} trong {}h", sessionId, ttl.toHours());
    }

    @Override
    public boolean isSessionBlacklisted(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return false;
        }
        return redisHelper.get(SESSION_KEY_PREFIX + sessionId) != null;
    }

    @Override
    public boolean isBlacklisted(String tokenId) {
        if (!StringUtils.hasText(tokenId)) {
            return false;
        }
        return redisHelper.get(REDIS_KEY_PREFIX + tokenId) != null;
    }
    
    private static Duration getDuration() {
        Jwt jwt = SecurityUtils.getJwt();
        if (jwt == null) {
            throw new IllegalStateException("No JWT found in security context.");
        }
        
        Long expiresInSeconds = SecurityUtils.getExpiresInSeconds();
        if (expiresInSeconds == null) {
            throw new IllegalStateException("JWT does not contain exp claim.");
        }
        
        if (expiresInSeconds <= 0) {
            throw new IllegalStateException("JWT is already expired.");
        }
        
        return Duration.ofSeconds(expiresInSeconds);
    }
}
