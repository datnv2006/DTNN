package com.business.common.service.impl;

import com.business.common.config.SsoProperties;
import com.business.common.dto.SsoAuthState;
import com.business.common.dto.SsoLoginTicket;
import com.business.common.entity.SyncOrgUnit;
import com.business.common.entity.SyncPosition;
import com.business.common.model.response.SsoTokenResponse;
import com.business.common.model.response.SsoUserInfoResponse;
import com.business.common.model.response.CurrentUserProfileResponse;
import com.business.common.repository.SyncOrgUnitRepository;
import com.business.common.repository.SyncPositionRepository;
import com.business.common.repository.SyncUserRepository;
import com.business.common.service.AccessTokenBlacklistService;
import com.business.common.service.SsoService;
import com.business.common.service.SsoStateStore;
import com.business.common.service.SsoTokenVerifier;
import com.fis.core.exception.BadRequestException;
import com.fis.core.helper.MessageHelper;
import com.fis.security.config.properties.KeycloakProperties;
import com.fis.security.keycloak.KeycloakRoleExtractor;
import com.fis.security.service.KeycloakS2STokenService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.business.common.constants.SsoConstants.Claim;
import static com.business.common.constants.SsoConstants.Param;
import static com.business.common.constants.SsoConstants.Path;
import static com.business.common.constants.SsoConstants.TokenField;
import static com.business.common.constants.SsoConstants.Value;

/**
 * Cài đặt luồng SSO Authorization Code + PKCE với Keycloak.
 *
 * @author system
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "sso.api", name = "enabled", havingValue = "true")
public class SsoServiceImpl implements SsoService {

    private static final int VERIFIER_BYTES = 64;
    private static final String BEARER = "Bearer ";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient keycloakClient;
    private final SsoProperties ssoProperties;
    private final SsoStateStore stateStore;
    private final SsoTokenVerifier tokenVerifier;
    private final AccessTokenBlacklistService blacklistService;
    private final MessageHelper messageHelper;
    private final KeycloakProperties keycloakProperties;
    private final ObjectProvider<KeycloakS2STokenService> s2sTokenProvider;
    private final ObjectProvider<SyncUserRepository> syncUserRepositoryProvider;
    private final ObjectProvider<SyncPositionRepository> syncPositionRepositoryProvider;
    private final ObjectProvider<SyncOrgUnitRepository> syncOrgUnitRepositoryProvider;

    private final String authorizeUri;
    private final String tokenUri;
    private final String issuerUri;
    private final String adminBaseUrl;
    private final String realm;
    private final String clientId;
    private final String clientSecret;

    @Autowired
    public SsoServiceImpl(@Qualifier("keycloakSsoRestClient") RestClient keycloakClient,
                          SsoProperties ssoProperties,
                          SsoStateStore stateStore,
                          SsoTokenVerifier tokenVerifier,
                          AccessTokenBlacklistService blacklistService,
                          MessageHelper messageHelper,
                          KeycloakProperties keycloakProperties,
                          ObjectProvider<KeycloakS2STokenService> s2sTokenProvider,
                          ObjectProvider<SyncUserRepository> syncUserRepositoryProvider,
                          ObjectProvider<SyncPositionRepository> syncPositionRepositoryProvider,
                          ObjectProvider<SyncOrgUnitRepository> syncOrgUnitRepositoryProvider) {
        this.keycloakClient = keycloakClient;
        this.ssoProperties = ssoProperties;
        this.stateStore = stateStore;
        this.tokenVerifier = tokenVerifier;
        this.blacklistService = blacklistService;
        this.messageHelper = messageHelper;
        this.keycloakProperties = keycloakProperties;
        this.s2sTokenProvider = s2sTokenProvider;
        this.syncUserRepositoryProvider = syncUserRepositoryProvider;
        this.syncPositionRepositoryProvider = syncPositionRepositoryProvider;
        this.syncOrgUnitRepositoryProvider = syncOrgUnitRepositoryProvider;

        this.issuerUri = trimTrailingSlash(keycloakProperties.getIssuerUri());
        if (!StringUtils.hasText(this.issuerUri)) {
            throw new IllegalStateException("keycloak.issuer-uri bắt buộc phải khai khi bật sso.api.enabled");
        }
        this.authorizeUri = this.issuerUri + Path.AUTHORIZE;
        this.tokenUri = this.issuerUri + Path.TOKEN;

        int idx = this.issuerUri.indexOf(Path.REALMS);
        this.adminBaseUrl = idx >= 0 ? this.issuerUri.substring(0, idx) : this.issuerUri;
        this.realm = idx >= 0 ? this.issuerUri.substring(idx + Path.REALMS.length()) : "";

        KeycloakProperties.ClientCredentials cc = keycloakProperties.getClientCredentials();
        this.clientId = cc.getClientId();
        this.clientSecret = cc.getClientSecret();

        log.info("SSO khởi tạo — issuer={}, realm={}, clientId={}, pkce={}, verifyIdToken={}",
                this.issuerUri, this.realm, this.clientId,
                ssoProperties.isPkceEnabled(), ssoProperties.isVerifyIdToken());
    }

    public SsoServiceImpl(RestClient keycloakClient,
                          SsoProperties ssoProperties,
                          SsoStateStore stateStore,
                          SsoTokenVerifier tokenVerifier,
                          AccessTokenBlacklistService blacklistService,
                          MessageHelper messageHelper,
                          KeycloakProperties keycloakProperties,
                          ObjectProvider<KeycloakS2STokenService> s2sTokenProvider) {
        this(keycloakClient, ssoProperties, stateStore, tokenVerifier, blacklistService,
                messageHelper, keycloakProperties, s2sTokenProvider, null, null, null);
    }

    // Chặng 1 — dựng URL đăng nhập

    @Override
    public SsoLoginTicket buildLoginUrl(String redirectUri, String browserIdFromCookie) {
        String resolved = resolveRedirectUri(redirectUri);
        String state = UUID.randomUUID().toString();
        String nonce = UUID.randomUUID().toString();

        // Dừng lại mã trình duyệt nếu cookie đã có. Sinh mới mỗi lần sẽ làm vô trường hợp mở
        // app ở hai tab rồi cả hai cùng bắt đầu đăng nhập: tab sau ghi đè cookie của tab trước.
        String browserId = StringUtils.hasText(browserIdFromCookie)
                ? browserIdFromCookie
                : UUID.randomUUID().toString();

        UriComponentsBuilder url = UriComponentsBuilder.fromUriString(authorizeUri)
                .queryParam(Param.CLIENT_ID, clientId)
                .queryParam(Param.RESPONSE_TYPE, Value.RESPONSE_TYPE_CODE)
                .queryParam(Param.SCOPE, ssoProperties.getScope())
                .queryParam(Param.STATE, state)
                .queryParam(Param.NONCE, nonce)
                .queryParam(Param.REDIRECT_URI, resolved);

        String verifier = null;
        if (ssoProperties.isPkceEnabled()) {
            verifier = newCodeVerifier();
            url.queryParam(Param.CODE_CHALLENGE, codeChallenge(verifier))
                    .queryParam(Param.CODE_CHALLENGE_METHOD, Value.PKCE_S256);
        }

        SsoAuthState authState = SsoAuthState.builder()
                .redirectUri(resolved)
                .codeVerifier(verifier)
                .nonce(nonce)
                .browserId(browserId)
                .build();
        try {
            stateStore.save(state, authState);
        } catch (DataAccessException e) {
            // Redis sập. PHẢI bọc lại: nhánh fallback của GlobalExceptionHandler echo ex.getMessage() ra client, mà message của Spring Data Redis chứa host:port.
            throw unavailableStore(e);
        }

        // state là giá trị bảo mật dùng một lần -> KHÔNG log ở mức INFO. Muốn soi thì bật DEBUG. Muốn soi thì bật DEBUG.
        log.info("Tạo yêu cầu đăng nhập SSO — redirectUri={}", resolved);
        log.debug("state vừa phát: {}", state);

        return new SsoLoginTicket(url.encode().toUriString(), browserId);
    }

    // Chặng 2 — đổi code lấy token

    @Override
    public SsoTokenResponse exchangeCode(String code, String state, String iss, String browserIdFromCookie) {
        if (!StringUtils.hasText(code)) {
            throw new BadRequestException(messageHelper.getMessage("sso.code.required"));
        }
        if (!StringUtils.hasText(state)) {
            throw new BadRequestException(messageHelper.getMessage("sso.state.required"));
        }
        if (StringUtils.hasText(iss) && !issuerUri.equals(trimTrailingSlash(iss))) {
            log.warn("Callback mang iss lạ: {} (mong đợi {})", iss, issuerUri);
            throw new BadRequestException(messageHelper.getMessage("sso.issuer.mismatch"));
        }

        SsoAuthState saved;
        try {
            saved = stateStore.consume(state).orElse(null);
        } catch (DataAccessException e) {
            throw unavailableStore(e);
        }
        if (saved == null) {
            log.warn("Không tìm thấy bản ghi state — hết hạn hoặc đã dùng");
            throw new BadRequestException(messageHelper.getMessage("sso.state.invalid"));
        }

        // Ràng buộc lần đăng nhập với TRÌNH DUYỆT đã khởi tạo nó (chặn login CSRF).
        if (!constantTimeEquals(saved.getBrowserId(), browserIdFromCookie)) {
            log.warn("Mã trình duyệt không khớp — callback không đến từ trình duyệt đã khởi tạo đăng nhập");
            throw new BadRequestException(messageHelper.getMessage("sso.state.mismatch"));
        }

        MultiValueMap<String, String> form = baseForm();
        form.add(Param.GRANT_TYPE, Value.GRANT_AUTHORIZATION_CODE);
        form.add(Param.CODE, code);
        form.add(Param.REDIRECT_URI, saved.getRedirectUri());
        if (StringUtils.hasText(saved.getCodeVerifier())) {
            form.add(Param.CODE_VERIFIER, saved.getCodeVerifier());
        }

        Map<String, Object> body = requestToken(form, "đổi authorization code");
        tokenVerifier.verifyIdTokenNonce(str(body.get(TokenField.ID_TOKEN)), saved.getNonce());

        log.info("Đăng nhập SSO thành công");
        return toTokenResponse(body);
    }

    @Override
    public SsoTokenResponse refresh(String refreshToken) {
        if (!StringUtils.hasText(refreshToken)) {
            throw new BadRequestException(messageHelper.getMessage("sso.refreshToken.required"));
        }
        MultiValueMap<String, String> form = baseForm();
        form.add(Param.GRANT_TYPE, Value.GRANT_REFRESH_TOKEN);
        form.add(Param.REFRESH_TOKEN, refreshToken);
        SsoTokenResponse token = toTokenResponse(requestToken(form, "làm mới token"));
        Optional<Jwt> jwtOpt = tokenVerifier.tryVerifyAccessToken(token.getAccessToken());
        if (jwtOpt.isEmpty()) {
            log.warn("Token vừa làm mới không qua được verify (phiên đã đăng xuất hoặc token không tin được)");
            throw new BadRequestException(messageHelper.getMessage("sso.token.rejected"));
        }
        return token;
    }

    // Đăng xuất & thông tin người dùng
    @Override
    public void logout(String accessToken) {
        Optional<Jwt> verified = tokenVerifier.tryVerifyForLogout(accessToken);
        if (verified.isEmpty()) {
            log.warn("Logout không kèm Bearer token hợp lệ — bỏ qua thu hồi token và kết thúc phiên Keycloak");
            return;
        }
        Jwt jwt = verified.get();

        blacklistService.blacklist(jwt);

        String sessionId = sessionIdOf(jwt);
        if (StringUtils.hasText(sessionId)) {
            blacklistService.blacklistSession(sessionId, ssoProperties.getSessionBlacklistTtl());
        } else {
            log.warn("Access token không có claim 'sid'/'session_state' — KHÔNG thu hồi được phiên.");
        }

        if (!ssoProperties.isBackchannelLogoutEnabled()) {
            log.info("sso.backchannel-logout-enabled=false — đã thu hồi access token, phiên SSO vẫn sống");
            return;
        }

        KeycloakS2STokenService s2s = s2sTokenProvider.getIfAvailable();
        if (s2s == null) {
            log.warn("Chưa bật keycloak.client-credentials — không kết thúc được phiên SSO của user {}",
                    jwt.getSubject());
            return;
        }

        String subject = jwt.getSubject();
        try {
            keycloakClient.post()
                    .uri(adminBaseUrl + Path.ADMIN_REALMS + realm
                            + Path.ADMIN_USERS + subject + Path.ADMIN_USER_LOGOUT)
                    .header(HttpHeaders.AUTHORIZATION, BEARER + s2s.getAccessToken())
                    .retrieve()
                    .toBodilessEntity();
            log.info("Đã kết thúc phiên SSO của user {}", subject);
        } catch (RestClientException e) {
            log.warn("Không kết thúc được phiên SSO của user {} (bỏ qua): {}", subject, e.getMessage());
        }
    }

    @Override
    public SsoUserInfoResponse currentUser(String accessToken) {
        Jwt jwt = tokenVerifier.verifyAccessToken(accessToken);
        return buildEnrichedUserInfo(jwt);
    }

    @Override
    public CurrentUserProfileResponse currentProfile(String accessToken) {
        SsoUserInfoResponse user = currentUser(accessToken);
        return CurrentUserProfileResponse.builder()
                .fullName(user.getFullName())
                .status(user.getStatus())
                .warehouseId(user.getWarehouseId())
                .warehouseLevel(user.getWarehouseLevel())
                .positionName(user.getPositionName())
                .orgUnitName(user.getOrgUnitName())
                .orgLevel(user.getOrgLevel())
                .build();
    }

    private SsoUserInfoResponse buildEnrichedUserInfo(Jwt jwt) {
        String sub = jwt.getSubject();
        String preferredUsername = jwt.getClaimAsString(Claim.PREFERRED_USERNAME);
        String email = jwt.getClaimAsString(Claim.EMAIL);
        String given = jwt.getClaimAsString(Claim.GIVEN_NAME);
        String family = jwt.getClaimAsString(Claim.FAMILY_NAME);
        String name = jwt.getClaimAsString(Claim.NAME);
        List<String> roles = authorities(jwt);
        Long userId = firstLong(jwt, Claim.USER_ID, Claim.EMP_ID);
        Long positionId = claimLong(jwt, Claim.POSITION_ID);
        Long orgUnitId = claimLong(jwt, Claim.ORG_UNIT_ID);
        Long warehouseId = claimLong(jwt, Claim.WAREHOUSE_ID);

        SsoUserInfoResponse.SsoUserInfoResponseBuilder builder = SsoUserInfoResponse.builder()
                .id(sub)
                .username(preferredUsername)
                .email(email)
                .firstName(given)
                .lastName(family)
            .fullName(firstText(jwt.getClaimAsString(Claim.FULL_NAME),
                StringUtils.hasText(name) ? name : joinName(given, family)))
            .userId(userId)
            .employeeCode(jwt.getClaimAsString(Claim.EMPLOYEE_CODE))
            .positionId(positionId)
            .orgId(firstLong(jwt, Claim.ORG_ID, Claim.ORG_UNIT_ID))
            .orgUnitId(orgUnitId)
            .warehouseId(warehouseId)
            .phone(jwt.getClaimAsString(Claim.PHONE))
            .status(claimInteger(jwt, Claim.STATUS))
                .roles(roles);


        if (roles != null && !roles.isEmpty()) {
            builder.roleCode(roles.get(0));
        }

        if (positionId != null && syncPositionRepositoryProvider != null) {
            SyncPositionRepository posRepo = syncPositionRepositoryProvider.getIfAvailable();
            if (posRepo != null) {
                posRepo.findById(positionId).ifPresent(pos -> builder.positionName(pos.getName()));
            }
        }

        if (orgUnitId != null && syncOrgUnitRepositoryProvider != null) {
            SyncOrgUnitRepository orgRepo = syncOrgUnitRepositoryProvider.getIfAvailable();
            if (orgRepo != null) {
                orgRepo.findById(orgUnitId).ifPresent(org -> builder
                        .orgUnitName(org.getName())
                        .orgLevel(org.getOrgLevel()));
            }
        }

        if (warehouseId != null && syncUserRepositoryProvider != null) {
            SyncUserRepository syncUserRepo = syncUserRepositoryProvider.getIfAvailable();
            if (syncUserRepo != null) {
                syncUserRepo.findWarehouseLevel(warehouseId).ifPresent(builder::warehouseLevel);
            }
        }

        return builder.build();
    }

    private static String firstText(String first, String fallback) {
        return StringUtils.hasText(first) ? first : fallback;
    }

    private static Long firstLong(Jwt jwt, String firstClaim, String fallbackClaim) {
        Long value = claimLong(jwt, firstClaim);
        return value != null ? value : claimLong(jwt, fallbackClaim);
    }

    private static Long claimLong(Jwt jwt, String claim) {
        Object value = jwt.getClaim(claim);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && StringUtils.hasText(text)) {
            try {
                return Long.valueOf(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static Integer claimInteger(Jwt jwt, String claim) {
        Long value = claimLong(jwt, claim);
        return value == null ? null : value.intValue();
    }

    //  Nội bộ

    private String resolveRedirectUri(String requested) {
        String candidate = StringUtils.hasText(requested)
                ? requested.trim()
                : ssoProperties.getDefaultRedirectUri();

        if (!StringUtils.hasText(candidate)) {
            throw new BadRequestException(messageHelper.getMessage("sso.redirectUri.required"));
        }
        List<String> allowed = ssoProperties.getAllowedRedirectUris();
        if (allowed == null || allowed.isEmpty() || !allowed.contains(candidate)) {
            log.warn("redirectUri bị từ chối: {} (allowlist: {})", candidate, allowed);
            throw new BadRequestException(messageHelper.getMessage("sso.redirectUri.notAllowed"));
        }
        return candidate;
    }

    private MultiValueMap<String, String> baseForm() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add(Param.CLIENT_ID, clientId);
        if (StringUtils.hasText(clientSecret)) {
            form.add(Param.CLIENT_SECRET, clientSecret);
        }
        return form;
    }

    private Map<String, Object> requestToken(MultiValueMap<String, String> form, String action) {
        try {
            Map<String, Object> body = keycloakClient.post()
                    .uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(MAP_TYPE);

            if (body == null || body.get(TokenField.ACCESS_TOKEN) == null) {
                throw new BadRequestException(messageHelper.getMessage("sso.token.failed"));
            }
            return body;
        } catch (HttpClientErrorException e) {
            log.warn("Keycloak từ chối {} ({}): {}", action, e.getStatusCode(), e.getResponseBodyAsString());
            throw new BadRequestException(messageHelper.getMessage("sso.token.rejected"), e);
        } catch (RestClientException e) {
            throw unavailable(action, e);
        }
    }

    /**
     * Redis (kho state) lỗi hoặc không tới được.
     */
    private BadRequestException unavailableStore(DataAccessException e) {
        log.error("Không truy cập được kho state (Redis): {}", e.getMessage(), e);
        return new BadRequestException(messageHelper.getMessage("sso.store.unavailable"));
    }

    /**
     * Keycloak lỗi hoặc không tới được.
     */
    private BadRequestException unavailable(String action, Exception e) {
        log.error("Không gọi được Keycloak khi {}: {}", action, e.getMessage(), e);
        return new BadRequestException(messageHelper.getMessage("sso.provider.unavailable"));
    }

    private SsoTokenResponse toTokenResponse(Map<String, Object> body) {
        return SsoTokenResponse.builder()
                .accessToken(str(body.get(TokenField.ACCESS_TOKEN)))
                .expiresIn(num(body.get(TokenField.EXPIRES_IN)))
                .refreshToken(str(body.get(TokenField.REFRESH_TOKEN)))
                .refreshExpiresIn(num(body.get(TokenField.REFRESH_EXPIRES_IN)))
                .tokenType(str(body.get(TokenField.TOKEN_TYPE)))
                .sessionState(str(body.get(TokenField.SESSION_STATE)))
                .scope(str(body.get(TokenField.SCOPE)))
                .build();
    }

    /** Id phiên SSO: ưu tiên sid, lùi về session_state với Keycloak cũ. */
    private static String sessionIdOf(Jwt jwt) {
        String sid = jwt.getClaimAsString(Claim.SID);
        return StringUtils.hasText(sid) ? sid : jwt.getClaimAsString(Claim.SESSION_STATE);
    }

    /** Quyền lấy CÙNG bộ trích với tầng authorization của fis-security (realm + client role). */
    private List<String> authorities(Jwt jwt) {
        return KeycloakRoleExtractor.extract(jwt, keycloakProperties).stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
    }

    private static String newCodeVerifier() {
        byte[] bytes = new byte[VERIFIER_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String codeChallenge(String verifier) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JRE không có SHA-256", e);
        }
    }

    /** So sánh không phụ thuộc thời gian, tránh rò rỉ tiền tố khớp qua thời gian phản hồi. */
    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static String joinName(String given, String family) {
        String joined = ((given == null ? "" : given) + " " + (family == null ? "" : family)).trim();
        return joined.isEmpty() ? null : joined;
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static Long num(Object v) {
        return v instanceof Number n ? n.longValue() : null;
    }

    private static String trimTrailingSlash(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.endsWith("/") ? t.substring(0, t.length() - 1) : t;
    }
}
