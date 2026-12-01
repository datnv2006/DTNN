package com.business.common.service.impl;

import com.business.common.config.SsoProperties;
import com.business.common.service.SsoTokenVerifier;
import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.UnauthorizedException;
import com.fis.core.helper.MessageHelper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Objects;
import java.util.Optional;

import static com.business.common.constants.SsoConstants.Claim;

/**
 * @author system
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "sso.api", name = "enabled", havingValue = "true")
public class SsoTokenVerifierImpl implements SsoTokenVerifier {

    private final JwtDecoder jwtDecoder;
    private final JwtDecoder logoutJwtDecoder;
    private final MessageHelper messageHelper;
    private final SsoProperties ssoProperties;

    public SsoTokenVerifierImpl(@Qualifier("ssoJwtDecoder") JwtDecoder jwtDecoder,
                                @Qualifier("ssoLogoutJwtDecoder") JwtDecoder logoutJwtDecoder,
                                MessageHelper messageHelper,
                                SsoProperties ssoProperties) {
        this.jwtDecoder = jwtDecoder;
        this.logoutJwtDecoder = logoutJwtDecoder;
        this.messageHelper = messageHelper;
        this.ssoProperties = ssoProperties;
    }

    @Override
    public Jwt verifyAccessToken(String token) {
        if (!StringUtils.hasText(token)) {
            throw new UnauthorizedException(messageHelper.getMessage("sso.token.required"));
        }
        return decode(jwtDecoder, token)
                .orElseThrow(() -> new UnauthorizedException(messageHelper.getMessage("sso.token.invalid")));
    }

    @Override
    public Optional<Jwt> tryVerifyAccessToken(String token) {
        return StringUtils.hasText(token) ? decode(jwtDecoder, token) : Optional.empty();
    }

    @Override
    public Optional<Jwt> tryVerifyForLogout(String token) {
        return StringUtils.hasText(token) ? decode(logoutJwtDecoder, token) : Optional.empty();
    }

    @Override
    public void verifyIdTokenNonce(String idToken, String expectedNonce) {
        if (!ssoProperties.isVerifyIdToken()) {
            return;
        }
        if (!StringUtils.hasText(idToken)) {
            log.warn("Keycloak không trả id_token — bỏ qua bước đối chiếu nonce");
            return;
        }

        Jwt jwt = decode(jwtDecoder, idToken)
                .orElseThrow(() -> new BadRequestException(messageHelper.getMessage("sso.idToken.invalid")));

        String actualNonce = jwt.getClaimAsString(Claim.NONCE);
        if (!Objects.equals(expectedNonce, actualNonce)) {
            log.warn("nonce của id_token không khớp bản ghi state — có thể là id_token phát lại");
            throw new BadRequestException(messageHelper.getMessage("sso.nonce.mismatch"));
        }
    }

    private Optional<Jwt> decode(JwtDecoder decoder, String token) {
        try {
            return Optional.of(decoder.decode(token));
        } catch (JwtException e) {
            log.warn("Token không hợp lệ: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
