package com.business.common.service.impl;

import com.business.common.config.SsoProperties;
import com.business.common.dto.SsoAuthState;
import com.business.common.dto.SsoLoginTicket;
import com.business.common.entity.SyncOrgUnit;
import com.business.common.entity.SyncPosition;
import com.business.common.repository.SyncOrgUnitRepository;
import com.business.common.repository.SyncPositionRepository;
import com.business.common.repository.SyncUserRepository;
import com.business.common.service.AccessTokenBlacklistService;
import com.business.common.service.SsoStateStore;
import com.business.common.service.SsoTokenVerifier;
import com.fis.core.exception.BadRequestException;
import com.fis.core.helper.MessageHelper;
import com.fis.security.config.properties.KeycloakProperties;
import com.fis.security.service.KeycloakS2STokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Test luồng SSO không cần Redis, Keycloak hay servlet container.
 *
 * <p>Trước khi tách {@link SsoStateStore} và {@link SsoTokenVerifier} thì lớp này không viết được:
 * {@code SsoServiceImpl} phụ thuộc trực tiếp {@code RedisHelper} và nhận
 * {@code HttpServletRequest}, nên mọi nhánh — kể cả nhánh chỉ kiểm tra allowlist — đều đòi Redis
 * thật + {@code MockHttpServletRequest}.</p>
 *
 * @author system
 */
class SsoServiceImplTest {

    private static final String ISSUER = "http://kc.local/realms/dtnn";
    private static final String ALLOWED = "http://localhost:4400/auth/sso/callback";
    private static final String OTHER_ALLOWED = "http://10.15.24.72:8095/auth/sso/callback";
    private static final String BROWSER_A = "browser-a";
    private static final String BROWSER_B = "browser-b";

    private InMemoryStateStore stateStore;
    private SsoTokenVerifier tokenVerifier;
    private AccessTokenBlacklistService blacklistService;
    private SsoProperties properties;
    private SsoServiceImpl service;
    private SyncUserRepository syncUserRepository;
    private SyncPositionRepository syncPositionRepository;
    private SyncOrgUnitRepository syncOrgUnitRepository;

    @BeforeEach
    void setUp() {
        stateStore = new InMemoryStateStore();
        tokenVerifier = mock(SsoTokenVerifier.class);
        blacklistService = mock(AccessTokenBlacklistService.class);
        syncUserRepository = mock(SyncUserRepository.class);
        syncPositionRepository = mock(SyncPositionRepository.class);
        syncOrgUnitRepository = mock(SyncOrgUnitRepository.class);

        properties = new SsoProperties();
        properties.getApi().setEnabled(true);
        properties.setAllowedRedirectUris(List.of(ALLOWED, OTHER_ALLOWED));
        properties.setDefaultRedirectUri(ALLOWED);

        service = new SsoServiceImpl(
                mock(RestClient.class),
                properties,
                stateStore,
                tokenVerifier,
                blacklistService,
                messageHelper(),
                keycloakProperties(),
                emptyProvider(),
                providerOf(syncUserRepository),
                providerOf(syncPositionRepository),
                providerOf(syncOrgUnitRepository));
    }

    // region buildLoginUrl

    @Test
    @DisplayName("buildLoginUrl: redirectUri ngoài allowlist bị từ chối, không ghi state nào")
    void rejectsRedirectUriOutsideAllowlist() {
        assertThatThrownBy(() -> service.buildLoginUrl("http://evil.example/steal", null))
                .isInstanceOf(BadRequestException.class);

        assertThat(stateStore.size()).isZero();
    }

    @Test
    @DisplayName("buildLoginUrl: không truyền redirectUri thì dùng sso.default-redirect-uri")
    void fallsBackToDefaultRedirectUri() {
        SsoLoginTicket ticket = service.buildLoginUrl(null, null);

        assertThat(queryParam(ticket.redirectUrl(), "redirect_uri")).isEqualTo(ALLOWED);
        assertThat(savedState(ticket).getRedirectUri()).isEqualTo(ALLOWED);
    }

    @Test
    @DisplayName("buildLoginUrl: allowlist rỗng thì từ chối tất cả, kể cả default")
    void rejectsEverythingWhenAllowlistEmpty() {
        properties.setAllowedRedirectUris(List.of());

        assertThatThrownBy(() -> service.buildLoginUrl(ALLOWED, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("buildLoginUrl: code_challenge đúng bằng base64url(SHA-256(code_verifier)) theo RFC 7636")
    void codeChallengeMatchesVerifier() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, null);

        String verifier = savedState(ticket).getCodeVerifier();
        assertThat(verifier).isNotBlank();
        assertThat(queryParam(ticket.redirectUrl(), "code_challenge_method")).isEqualTo("S256");
        assertThat(queryParam(ticket.redirectUrl(), "code_challenge")).isEqualTo(s256(verifier));
    }

    @Test
    @DisplayName("buildLoginUrl: tắt PKCE thì không gửi code_challenge và không lưu verifier")
    void omitsPkceWhenDisabled() {
        properties.setPkceEnabled(false);

        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, null);

        assertThat(queryParam(ticket.redirectUrl(), "code_challenge")).isNull();
        assertThat(savedState(ticket).getCodeVerifier()).isNull();
    }

    @Test
    @DisplayName("buildLoginUrl: state và nonce khác nhau ở mỗi lần gọi")
    void issuesFreshStatePerCall() {
        SsoLoginTicket first = service.buildLoginUrl(ALLOWED, null);
        SsoLoginTicket second = service.buildLoginUrl(ALLOWED, null);

        assertThat(stateOf(first)).isNotEqualTo(stateOf(second));
        assertThat(savedState(first).getNonce()).isNotEqualTo(savedState(second).getNonce());
    }

    @Test
    @DisplayName("buildLoginUrl: chưa có cookie thì sinh mã trình duyệt mới")
    void mintsBrowserIdWhenCookieAbsent() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, null);

        assertThat(ticket.browserId()).isNotBlank();
        assertThat(savedState(ticket).getBrowserId()).isEqualTo(ticket.browserId());
    }

    @Test
    @DisplayName("buildLoginUrl: có cookie thì DÙNG LẠI mã cũ, không sinh mã mới")
    void reusesBrowserIdFromCookie() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER_A);

        assertThat(ticket.browserId()).isEqualTo(BROWSER_A);
        assertThat(savedState(ticket).getBrowserId()).isEqualTo(BROWSER_A);
    }

    @Test
    @DisplayName("buildLoginUrl: Redis sập thì trả lỗi có kiểm soát, không để lộ host:port")
    void wrapsStoreFailureOnSave() {
        stateStore.failWith(new DataAccessResourceFailureException(
                "Unable to connect to Redis at 10.15.24.72:6379"));

        assertThatThrownBy(() -> service.buildLoginUrl(ALLOWED, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageNotContaining("10.15.24.72")
                .hasMessageNotContaining("6379");
    }

    // endregion

    // region Nhieu tab dang nhap song song

    @Test
    @DisplayName("Hai tab cùng trình duyệt cùng đăng nhập: CẢ HAI đều giữ được ràng buộc")
    void twoTabsSameBrowserBothStayBound() {
        // Kich ban thuc: phien het han -> ca hai tab dang mo deu bi day ve /auth -> ca hai goi
        // /auth/sso/login. Neu ghim thang `state` vao cookie thi tab sau ghi de cookie tab truoc
        // va tab truoc dang nhap THAT BAI. Ghim ma trinh duyet thi ca hai dung chung mot gia tri.
        SsoLoginTicket tabA = service.buildLoginUrl(ALLOWED, BROWSER_A);
        SsoLoginTicket tabB = service.buildLoginUrl(ALLOWED, tabA.browserId());

        assertThat(stateOf(tabA)).isNotEqualTo(stateOf(tabB));
        assertThat(tabB.browserId()).isEqualTo(BROWSER_A);
        assertThat(savedState(tabA).getBrowserId()).isEqualTo(BROWSER_A);
        assertThat(savedState(tabB).getBrowserId()).isEqualTo(BROWSER_A);
    }

    // endregion

    // region exchangeCode

    @Test
    @DisplayName("exchangeCode: mã trình duyệt không khớp thì từ chối (chặn login CSRF)")
    void rejectsWhenBrowserIdDoesNotMatch() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER_A);
        String state = stateOf(ticket);

        assertThatThrownBy(() -> service.exchangeCode("the-code", state, null, BROWSER_B))
                .isInstanceOf(BadRequestException.class);

        // state ĐÃ bị tiêu thụ: browserId nằm trong bản ghi nên phải consume mới đọc được, và
        // consume là GETDEL nguyên tử. Đây là hướng fail-closed có chủ ý — xem javadoc exchangeCode.
        assertThat(stateStore.get(state)).isNull();
    }

    @Test
    @DisplayName("exchangeCode: thiếu cookie mã trình duyệt thì từ chối, không coi null là khớp")
    void rejectsWhenBrowserCookieMissing() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER_A);
        String state = stateOf(ticket);

        assertThatThrownBy(() -> service.exchangeCode("the-code", state, null, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("exchangeCode: iss lạ thì từ chối TRƯỚC khi tiêu thụ state")
    void rejectsForeignIssuer() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER_A);
        String state = stateOf(ticket);

        assertThatThrownBy(() ->
                service.exchangeCode("the-code", state, "http://evil.example/realms/dtnn", BROWSER_A))
                .isInstanceOf(BadRequestException.class);

        // Guard re (khong cham Redis) chay truoc -> state cua nguoi dung that con nguyen.
        assertThat(stateStore.get(state)).isNotNull();
    }

    @Test
    @DisplayName("exchangeCode: iss có dấu / ở cuối vẫn coi là khớp")
    void acceptsIssuerWithTrailingSlash() {
        // state khong ton tai trong store -> loi phai la state.invalid, chung to da QUA duoc buoc
        // so iss (neu iss bi coi la lech thi hong som hon).
        assertThatThrownBy(() ->
                service.exchangeCode("the-code", "khong-ton-tai", ISSUER + "/", BROWSER_A))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("state");
    }

    @Test
    @DisplayName("exchangeCode: state hợp lệ nhưng đã dùng/hết hạn thì từ chối")
    void rejectsUnknownState() {
        assertThatThrownBy(() -> service.exchangeCode("the-code", "la-hoac-het-han", null, BROWSER_A))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("state");
    }

    @Test
    @DisplayName("exchangeCode: dùng lại state đã tiêu thụ thì từ chối (chặn phát lại)")
    void rejectsReplayedState() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER_A);
        String state = stateOf(ticket);

        // Lan 1 hong o buoc doi token (RestClient la mock) — khong quan trong, dieu can la state
        // bi tieu thu. Lan 2 phai bao state.invalid.
        assertThatThrownBy(() -> service.exchangeCode("the-code", state, null, BROWSER_A))
                .isInstanceOf(Exception.class);
        assertThatThrownBy(() -> service.exchangeCode("the-code", state, null, BROWSER_A))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("state");
    }

    @Test
    @DisplayName("exchangeCode: thiếu code hoặc state thì từ chối ngay")
    void rejectsMissingParams() {
        assertThatThrownBy(() -> service.exchangeCode("", "st", null, BROWSER_A))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.exchangeCode("code", "", null, BROWSER_A))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("exchangeCode: Redis sập thì trả lỗi có kiểm soát, không để lộ host:port")
    void wrapsStoreFailureOnConsume() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER_A);
        String state = stateOf(ticket);
        stateStore.failWith(new DataAccessResourceFailureException(
                "Unable to connect to Redis at 10.15.24.72:6379"));

        assertThatThrownBy(() -> service.exchangeCode("the-code", state, null, BROWSER_A))
                .isInstanceOf(BadRequestException.class)
                .hasMessageNotContaining("10.15.24.72")
                .hasMessageNotContaining("6379");
    }

    // endregion

    // region refresh & logout

    @Test
    @DisplayName("refresh: thiếu refresh token thì từ chối, không gọi Keycloak")
    void rejectsBlankRefreshToken() {
        assertThatThrownBy(() -> service.refresh(" "))
                .isInstanceOf(BadRequestException.class);
    }

        @Test
        @DisplayName("currentUser: lấy thuộc tính user từ claim Keycloak và tra thông tin tham chiếu từ DB")
        void currentUserMapsKeycloakClaimsAndDatabaseReferences() {
        Jwt jwt = Jwt.withTokenValue("t")
            .header("alg", "RS256")
            .claim("sub", "keycloak-user-id")
            .claim("preferred_username", "user-a")
            .claim("email", "user@example.com")
            .claim("given_name", "Van")
            .claim("family_name", "A")
            .claim("fullName", "Nguyen Van A")
            .claim("userId", "1001")
            .claim("employeeCode", "EMP-001")
            .claim("positionId", "10")
            .claim("orgUnitId", 20L)
            .claim("warehouseId", "30")
            .claim("phone", "0900000000")
            .claim("status", "1")
            .expiresAt(Instant.now().plus(5, ChronoUnit.MINUTES))
            .build();
        when(tokenVerifier.verifyAccessToken("t")).thenReturn(jwt);
        when(syncPositionRepository.findById(10L)).thenReturn(Optional.of(SyncPosition.builder()
            .positionId(10L).name("Truong phong").build()));
        when(syncOrgUnitRepository.findById(20L)).thenReturn(Optional.of(SyncOrgUnit.builder()
            .orgUnitId(20L).name("Cuc DTNN").orgLevel("CUC").build()));
        when(syncUserRepository.findWarehouseLevel(30L)).thenReturn(Optional.of("TONG"));

        var user = service.currentUser("t");

        assertThat(user.getId()).isEqualTo("keycloak-user-id");
        assertThat(user.getUsername()).isEqualTo("user-a");
        assertThat(user.getFullName()).isEqualTo("Nguyen Van A");
        assertThat(user.getUserId()).isEqualTo(1001L);
        assertThat(user.getEmployeeCode()).isEqualTo("EMP-001");
        assertThat(user.getPositionId()).isEqualTo(10L);
        assertThat(user.getPositionName()).isEqualTo("Truong phong");
        assertThat(user.getOrgId()).isEqualTo(20L);
        assertThat(user.getOrgUnitName()).isEqualTo("Cuc DTNN");
        assertThat(user.getOrgLevel()).isEqualTo("CUC");
        assertThat(user.getWarehouseId()).isEqualTo(30L);
        assertThat(user.getWarehouseLevel()).isEqualTo("TONG");
        assertThat(user.getPhone()).isEqualTo("0900000000");
        assertThat(user.getStatus()).isEqualTo(1);
        assertThat(service.currentProfile("t").getOrgLevel()).isEqualTo("CUC");
        verify(syncUserRepository, never()).findByUsername(any());
        verify(syncUserRepository, never()).findByKeycloakId(any());
        }

    @Test
    @DisplayName("logout: token không verify được thì không thu hồi gì, không gọi Keycloak")
    void logoutWithInvalidTokenIsNoOp() {
        when(tokenVerifier.tryVerifyForLogout(any())).thenReturn(Optional.empty());

        service.logout("token-bia-dat");

        verifyNoInteractions(blacklistService);
    }

    @Test
    @DisplayName("logout: token hợp lệ thì access token bị thu hồi (không chỉ kết thúc phiên SSO)")
    void logoutRevokesAccessToken() {
        Jwt jwt = jwt();
        when(tokenVerifier.tryVerifyForLogout("t")).thenReturn(Optional.of(jwt));

        service.logout("t");

        verify(blacklistService).blacklist(jwt);
    }

    @Test
    @DisplayName("logout: tắt backchannel vẫn phải thu hồi access token")
    void logoutStillRevokesWhenBackchannelDisabled() {
        properties.setBackchannelLogoutEnabled(false);
        Jwt jwt = jwt();
        when(tokenVerifier.tryVerifyForLogout("t")).thenReturn(Optional.of(jwt));

        service.logout("t");

        verify(blacklistService).blacklist(jwt);
    }

    @Test
    @DisplayName("logout: thu hồi cả PHIÊN theo sid, không chỉ jti (bịt đường refresh quay lại)")
    void logoutRevokesSession() {
        // Chan theo jti chi giet token dang cam. Refresh token van song -> mot luot
        // /auth/refresh-token cho ra access token MOI (jti moi, lot blacklist). Duong giet refresh
        // token la Keycloak Admin, nhung loi goi do best-effort (thieu manage-users la 403).
        Jwt jwt = jwtWith("sid", "sess-1");
        when(tokenVerifier.tryVerifyForLogout("t")).thenReturn(Optional.of(jwt));

        service.logout("t");

        verify(blacklistService).blacklist(jwt);
        verify(blacklistService).blacklistSession("sess-1", properties.getSessionBlacklistTtl());
    }

    @Test
    @DisplayName("logout: Keycloak cũ không phát sid thì lùi về session_state")
    void logoutFallsBackToSessionState() {
        Jwt jwt = jwtWith("session_state", "sess-2");
        when(tokenVerifier.tryVerifyForLogout("t")).thenReturn(Optional.of(jwt));

        service.logout("t");

        verify(blacklistService).blacklistSession("sess-2", properties.getSessionBlacklistTtl());
    }

    @Test
    @DisplayName("logout: không có sid lẫn session_state thì không thu hồi phiên, vẫn thu hồi token")
    void logoutWithoutSessionClaim() {
        Jwt jwt = jwt();
        when(tokenVerifier.tryVerifyForLogout("t")).thenReturn(Optional.of(jwt));

        service.logout("t");

        verify(blacklistService).blacklist(jwt);
        verify(blacklistService, never()).blacklistSession(any(), any());
    }

    @Test
    @DisplayName("logout: access token ĐÃ HẾT HẠN vẫn phải thu hồi được phiên")
    void logoutWorksWithExpiredAccessToken() {
        // Access token cua realm nay song 300s (do tren token that 2026-09-03). Neu logout doi
        // token con hieu luc thi ngoi doc mot trang 6 phut roi bam Dang xuat la logout KHONG lam
        // gi ca, ma FE van nhan 200 "Dang xuat thanh cong". Do la duong di MAC DINH.
        Jwt expired = Jwt.withTokenValue("t")
                .header("alg", "RS256")
                .claim("jti", "jti-cu")
                .claim("sid", "sess-1")
                .expiresAt(Instant.now().minus(10, ChronoUnit.MINUTES))
                .build();
        when(tokenVerifier.tryVerifyForLogout("t")).thenReturn(Optional.of(expired));

        service.logout("t");

        // Phien PHAI bi thu hoi. Rieng jti thi khong can: token da chet tu nhien roi.
        verify(blacklistService).blacklistSession("sess-1", properties.getSessionBlacklistTtl());
    }

    @Test
    @DisplayName("logout: không kèm token thì không chạm tới blacklist")
    void logoutWithoutTokenIsNoOp() {
        when(tokenVerifier.tryVerifyForLogout(null)).thenReturn(Optional.empty());

        service.logout(null);

        verify(blacklistService, never()).blacklist(any());
    }

    // endregion

    // region helpers

    private static Jwt jwtWith(String sessionClaim, String value) {
        return Jwt.withTokenValue("t")
                .header("alg", "RS256")
                .claim("sub", "user-1")
                .claim("jti", "jti-1")
                .claim(sessionClaim, value)
                .expiresAt(Instant.now().plus(5, ChronoUnit.MINUTES))
                .build();
    }

    private static Jwt jwt() {
        return Jwt.withTokenValue("t")
                .header("alg", "RS256")
                .claim("sub", "user-1")
                .claim("jti", "jti-1")
                .expiresAt(Instant.now().plus(5, ChronoUnit.MINUTES))
                .build();
    }

    /** {@code state} chỉ còn nằm trong query của URL authorize — ticket không mang nó ra ngoài. */
    private static String stateOf(SsoLoginTicket ticket) {
        return queryParam(ticket.redirectUrl(), "state");
    }

    private SsoAuthState savedState(SsoLoginTicket ticket) {
        return stateStore.get(stateOf(ticket));
    }

    private static String queryParam(String url, String name) {
        List<String> values = UriComponentsBuilder.fromUriString(url).build().getQueryParams().get(name);
        if (values == null || values.isEmpty()) {
            return null;
        }
        // buildLoginUrl trả URL đã encode -> giải mã lại để so với giá trị gốc.
        return URLDecoder.decode(values.get(0), StandardCharsets.UTF_8);
    }

    private static String s256(String verifier) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static MessageHelper messageHelper() {
        StaticMessageSource source = new StaticMessageSource();
        source.setUseCodeAsDefaultMessage(true);
        return new MessageHelper(source);
    }

    private static KeycloakProperties keycloakProperties() {
        KeycloakProperties props = new KeycloakProperties();
        props.setIssuerUri(ISSUER);
        props.getClientCredentials().setClientId("dtnn-client-id");
        props.getClientCredentials().setClientSecret("secret");
        return props;
    }

    /** {@code getIfAvailable()} mặc định trả null khi {@code getObject()} ném NoSuchBeanDefinition. */
    private static ObjectProvider<KeycloakS2STokenService> emptyProvider() {
        return new ObjectProvider<>() {
            @Override
            public KeycloakS2STokenService getObject() throws BeansException {
                throw new org.springframework.beans.factory.NoSuchBeanDefinitionException(
                        KeycloakS2STokenService.class);
            }

            @Override
            public KeycloakS2STokenService getObject(Object... args) throws BeansException {
                return getObject();
            }
        };
    }

    private static <T> ObjectProvider<T> providerOf(T instance) {
        return new ObjectProvider<>() {
            @Override
            public T getObject() throws BeansException {
                return instance;
            }

            @Override
            public T getObject(Object... args) throws BeansException {
                return instance;
            }

            @Override
            public T getIfAvailable() throws BeansException {
                return instance;
            }
        };
    }

    /** Cài đặt {@link SsoStateStore} trong bộ nhớ — thay Redis. */
    private static final class InMemoryStateStore implements SsoStateStore {

        private final Map<String, SsoAuthState> data = new HashMap<>();
        private RuntimeException failure;

        /** Mô phỏng Redis sập cho những lời gọi tiếp theo. */
        void failWith(RuntimeException e) {
            this.failure = e;
        }

        @Override
        public void save(String state, SsoAuthState value) {
            raiseIfFailing();
            data.put(state, value);
        }

        @Override
        public Optional<SsoAuthState> consume(String state) {
            raiseIfFailing();
            return Optional.ofNullable(data.remove(state));
        }

        private void raiseIfFailing() {
            if (failure != null) {
                throw failure;
            }
        }

        SsoAuthState get(String state) {
            return data.get(state);
        }

        int size() {
            return data.size();
        }
    }

    // endregion
}
