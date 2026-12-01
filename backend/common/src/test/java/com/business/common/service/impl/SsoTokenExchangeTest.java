package com.business.common.service.impl;

import com.business.common.config.SsoProperties;
import com.business.common.dto.SsoAuthState;
import com.business.common.dto.SsoLoginTicket;
import com.business.common.entity.SyncOrgUnit;
import com.business.common.entity.SyncPosition;
import com.business.common.entity.SyncUser;
import com.business.common.model.response.SsoTokenResponse;
import com.business.common.repository.SyncOrgUnitRepository;
import com.business.common.repository.SyncPositionRepository;
import com.business.common.repository.SyncUserRepository;
import com.business.common.service.AccessTokenBlacklistService;
import com.business.common.service.SsoStateStore;
import com.business.common.service.SsoTokenVerifier;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Test chặng đổi token với Keycloak GIẢ ({@link MockRestServiceServer}) — phủ được happy path mà
 * {@link SsoServiceImplTest} không phủ nổi vì ở đó {@code RestClient} là mock trơn.
 *
 * <p>Giá trị chính: khẳng định được ba bất biến mà chỉ đọc code thì phải tin lời comment —
 * {@code redirect_uri} gửi Keycloak lấy từ BẢN GHI STATE (không phải từ client), {@code id_token}
 * KHÔNG chảy ra response của FE, và một lượt refresh sau khi đã đăng xuất bị từ chối.</p>
 *
 * @author system
 */
class SsoTokenExchangeTest {

    private static final String ISSUER = "http://kc.local/realms/dtnn";
    private static final String TOKEN_URI = ISSUER + "/protocol/openid-connect/token";
    private static final String ALLOWED = "http://localhost:4400/auth/sso/callback";
    private static final String BROWSER = "browser-a";

    private static final String TOKEN_JSON = """
            {
              "access_token": "at-new",
              "expires_in": 300,
              "refresh_token": "rt-new",
              "refresh_expires_in": 1800,
              "token_type": "Bearer",
              "id_token": "it-new",
              "session_state": "sess-1",
              "scope": "openid profile email"
            }
            """;

    /** Body form đã gửi Keycloak, bắt ngay trong matcher (sau khi chạy thì không đọc lại được). */
    private final AtomicReference<String> sentBody = new AtomicReference<>("");

    private MockRestServiceServer server;
    private InMemoryStateStore stateStore;
    private SsoTokenVerifier tokenVerifier;
    private SsoProperties properties;
    private SsoServiceImpl service;
    private SyncUserRepository syncUserRepository;
    private SyncPositionRepository syncPositionRepository;
    private SyncOrgUnitRepository syncOrgUnitRepository;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();

        stateStore = new InMemoryStateStore();
        tokenVerifier = mock(SsoTokenVerifier.class);
        syncUserRepository = mock(SyncUserRepository.class);
        syncPositionRepository = mock(SyncPositionRepository.class);
        syncOrgUnitRepository = mock(SyncOrgUnitRepository.class);

        properties = new SsoProperties();
        properties.getApi().setEnabled(true);
        properties.setAllowedRedirectUris(List.of(ALLOWED));
        properties.setDefaultRedirectUri(ALLOWED);

        service = new SsoServiceImpl(
                builder.build(),
                properties,
                stateStore,
                tokenVerifier,
                mock(AccessTokenBlacklistService.class),
                messageHelper(),
                keycloakProperties(),
                emptyProvider(),
                providerOf(syncUserRepository),
                providerOf(syncPositionRepository),
                providerOf(syncOrgUnitRepository));
    }

    // region exchangeCode — happy path

    @Test
    @DisplayName("exchangeCode: gửi Keycloak đúng grant + code_verifier, và redirect_uri lấy từ BẢN GHI STATE")
    void sendsFormBuiltFromStoredState() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER);
        String state = stateOf(ticket);
        String verifier = stateStore.get(state).getCodeVerifier();
        stubToken();
        stubVerifierAccepts();

        service.exchangeCode("the-code", state, null, BROWSER);

        // redirect_uri KHÔNG lấy từ tham số client gửi lần hai: Keycloak so khớp nguyên văn với giá
        // trị đã dùng ở bước authorize, và tin client là mở đường cho kẻ tấn công đổi nó.
        server.verify();
        assertThat(sentForm()).containsEntry("grant_type", "authorization_code")
                .containsEntry("code", "the-code")
                .containsEntry("redirect_uri", ALLOWED)
                .containsEntry("code_verifier", verifier)
                .containsEntry("client_id", "dtnn-client-id")
                .containsEntry("client_secret", "secret");
    }

    @Test
    @DisplayName("exchangeCode: trả đủ 4 field snake_case FE cần, và KHÔNG trả id_token")
    void returnsSnakeCaseWithoutIdToken() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER);
        stubToken();
        stubVerifierAccepts();

        SsoTokenResponse res = service.exchangeCode("the-code", stateOf(ticket), null, BROWSER);

        assertThat(res.getAccessToken()).isEqualTo("at-new");
        assertThat(res.getExpiresIn()).isEqualTo(300L);
        assertThat(res.getRefreshToken()).isEqualTo("rt-new");
        assertThat(res.getRefreshExpiresIn()).isEqualTo(1800L);

        // Kiểm trên JSON THẬT: FE không dùng id_token, đưa thêm vào response chỉ mở rộng bề mặt lộ.
        Map<String, Object> json = new ObjectMapper()
                .convertValue(res, new TypeReference<Map<String, Object>>() {
                });
        assertThat(json).containsKeys("access_token", "expires_in", "refresh_token", "refresh_expires_in")
                .doesNotContainKey("id_token")
                .doesNotContainKey("accessToken");
    }

    @Test
    @DisplayName("exchangeCode: đối chiếu nonce của id_token với nonce đã phát ở bước authorize")
    void verifiesIdTokenNonceFromState() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER);
        String state = stateOf(ticket);
        String nonce = stateStore.get(state).getNonce();
        stubToken();
        stubVerifierAccepts();

        service.exchangeCode("the-code", state, null, BROWSER);

        verify(tokenVerifier).verifyIdTokenNonce("it-new", nonce);
    }

    @Test
    @DisplayName("exchangeCode: chỉ trả token, không trả user_info")
    void exchangeCodeReturnsTokenOnly() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER);
        stubToken();

        Jwt jwt = Jwt.withTokenValue("at-new")
                .header("alg", "RS256")
                .claim("sub", "keycloak-uuid-123")
                .claim("preferred_username", "nguoiThucHien")
                .claim("email", "test@dtnn.gov.vn")
                .claim("name", "Nguyễn Văn A")
                .expiresAt(Instant.now().plus(5, ChronoUnit.MINUTES))
                .build();
        when(tokenVerifier.tryVerifyAccessToken("at-new")).thenReturn(Optional.of(jwt));

        SyncUser syncUser = SyncUser.builder()
                .userId(1001L)
                .username("nguoiThucHien")
                .keycloakId("keycloak-uuid-123")
                .fullName("Nguyễn Văn A")
                .employeeCode("EMP-001")
                .positionId(10L)
                .orgUnitId(20L)
                .warehouseId(30L)
                .phone("0987654321")
                .status(1)
                .build();
        when(syncUserRepository.findByUsername("nguoiThucHien")).thenReturn(Optional.of(syncUser));

        SyncPosition position = SyncPosition.builder()
                .positionId(10L)
                .code("TP")
                .name("Trưởng phòng")
                .status(1)
                .build();
        when(syncPositionRepository.findById(10L)).thenReturn(Optional.of(position));

        SyncOrgUnit orgUnit = SyncOrgUnit.builder()
                .orgUnitId(20L)
                .code("CUC_DTNN")
                .name("Cục ĐTNN")
                .orgLevel("CUC")
                .status(1)
                .build();
        when(syncOrgUnitRepository.findById(20L)).thenReturn(Optional.of(orgUnit));

        SsoTokenResponse res = service.exchangeCode("the-code", stateOf(ticket), null, BROWSER);

        assertThat(res.getUserInfo()).isNull();
    }

    // endregion

    // region exchangeCode — Keycloak tra loi

    @Test
    @DisplayName("exchangeCode: Keycloak trả 400 -> lỗi có kiểm soát, không lộ URL nội bộ")
    void mapsKeycloakClientError() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER);
        server.expect(requestTo(TOKEN_URI)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":\"invalid_grant\"}"));

        String state = stateOf(ticket);
        assertThatThrownBy(() -> service.exchangeCode("expired", state, null, BROWSER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("sso.token.rejected")
                .hasMessageNotContaining("kc.local");
    }

    @Test
    @DisplayName("exchangeCode: Keycloak trả 500 -> báo nhà cung cấp lỗi, không lộ URL nội bộ")
    void mapsKeycloakServerError() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER);
        server.expect(requestTo(TOKEN_URI)).andRespond(withServerError());

        String state = stateOf(ticket);
        assertThatThrownBy(() -> service.exchangeCode("the-code", state, null, BROWSER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("sso.provider.unavailable")
                .hasMessageNotContaining("kc.local");
    }

    @Test
    @DisplayName("exchangeCode: body 200 nhưng thiếu access_token -> vẫn coi là thất bại")
    void rejectsResponseWithoutAccessToken() {
        SsoLoginTicket ticket = service.buildLoginUrl(ALLOWED, BROWSER);
        server.expect(requestTo(TOKEN_URI))
                .andRespond(withSuccess("{\"token_type\":\"Bearer\"}", MediaType.APPLICATION_JSON));

        String state = stateOf(ticket);
        assertThatThrownBy(() -> service.exchangeCode("the-code", state, null, BROWSER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("sso.token.failed");
    }

    // endregion

    // region refresh

    @Test
    @DisplayName("refresh: trả token mới khi phiên còn hiệu lực")
    void refreshReturnsNewTokens() {
        stubToken();
        stubVerifierAccepts();

        SsoTokenResponse res = service.refresh("rt-old");

        server.verify();
        assertThat(sentForm()).containsEntry("grant_type", "refresh_token")
                .containsEntry("refresh_token", "rt-old");
        assertThat(res.getAccessToken()).isEqualTo("at-new");
    }

    @Test
    @DisplayName("refresh: phiên ĐÃ đăng xuất thì từ chối, dù Keycloak vẫn cấp token mới")
    void refreshRejectedAfterLogout() {
        // Kich ban that: logout da ghi "sid nay da dang xuat", nhung lenh Keycloak Admin bi 403 vi
        // thieu role manage-users -> phia Keycloak phien VAN SONG va no cap token moi binh thuong.
        // Token moi co jti MOI nen lot nhanh chan theo jti; nhanh chan theo sid moi bat duoc.
        stubToken();
        when(tokenVerifier.tryVerifyAccessToken(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.refresh("rt-old"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("sso.token.rejected");
    }

    // endregion

    // region helpers

    private void stubToken() {
        server.expect(requestTo(TOKEN_URI))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(req -> sentBody.set(((MockClientHttpRequest) req).getBodyAsString()))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    }

    private void stubVerifierAccepts() {
        when(tokenVerifier.tryVerifyAccessToken(any())).thenReturn(Optional.of(
                Jwt.withTokenValue("at-new")
                        .header("alg", "RS256")
                        .claim("sub", "user-1")
                        .claim("jti", "jti-new")
                        .claim("sid", "sess-1")
                        .expiresAt(Instant.now().plus(5, ChronoUnit.MINUTES))
                        .build()));
    }

    private Map<String, String> sentForm() {
        Map<String, String> form = new HashMap<>();
        String body = sentBody.get();
        for (String pair : body.split("&")) {
            int i = pair.indexOf('=');
            if (i > 0) {
                form.put(URLDecoder.decode(pair.substring(0, i), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8));
            }
        }
        return form;
    }

    private static String stateOf(SsoLoginTicket ticket) {
        List<String> values = UriComponentsBuilder.fromUriString(ticket.redirectUrl())
                .build().getQueryParams().get("state");
        return values == null || values.isEmpty() ? null : values.get(0);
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

    private static final class InMemoryStateStore implements SsoStateStore {

        private final Map<String, SsoAuthState> data = new HashMap<>();

        @Override
        public void save(String state, SsoAuthState value) {
            data.put(state, value);
        }

        @Override
        public Optional<SsoAuthState> consume(String state) {
            return Optional.ofNullable(data.remove(state));
        }

        SsoAuthState get(String state) {
            return data.get(state);
        }
    }

    // endregion
}
