package com.fis.bpm.client.config;

import com.fis.bpm.client.config.properties.BpmClientProperties;
import com.fis.bpm.client.interceptor.ClientTokenRelayInterceptor;
import com.fis.security.config.properties.KeycloakProperties;
import com.fis.security.interceptor.ClientCredentialsBearerAuthInterceptor;
import com.fis.security.service.KeycloakS2STokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * {@code bpm.client.service-token-fallback}: callback QLVB (chỉ có HMAC, không token người dùng) gọi bpm phải mang token
 * client-credentials — 28/10 thiếu nên bpm trả 401, chứng từ kẹt Chờ duyệt. Có token người dùng thì vẫn ưu tiên.
 */
class BpmServiceTokenFallbackTest {

    private static final String URL = "http://bpm.test/api/bpm/ping";

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<ClientCredentialsBearerAuthInterceptor> serviceToken() {
        KeycloakS2STokenService tokens = mock(KeycloakS2STokenService.class);
        when(tokens.getAccessToken()).thenReturn("s2s-token");
        ObjectProvider<KeycloakS2STokenService> tokenProvider = mock(ObjectProvider.class);
        when(tokenProvider.getIfAvailable()).thenReturn(tokens);
        KeycloakProperties kc = new KeycloakProperties();
        kc.getClientCredentials().setEnabled(true);
        ObjectProvider<ClientCredentialsBearerAuthInterceptor> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(new ClientCredentialsBearerAuthInterceptor(tokenProvider, kc));
        return provider;
    }

    private static RestClient client(boolean fallback, MockRestServiceServer[] server) {
        RestClient.Builder builder = RestClient.builder();
        server[0] = MockRestServiceServer.bindTo(builder).build();
        builder.requestInterceptor(new ClientTokenRelayInterceptor());
        BpmClientProperties props = new BpmClientProperties();
        props.setAuthMode(BpmClientProperties.AuthMode.NONE);
        props.setServiceTokenFallback(fallback);
        BpmRestClientConfig.applyServiceTokenFallback(builder, props, serviceToken());
        return builder.build();
    }

    @Test
    @DisplayName("Không có token người dùng (callback máy-với-máy) ⇒ gắn token client-credentials")
    void noUserTokenUsesServiceToken() {
        MockRestServiceServer[] server = new MockRestServiceServer[1];
        RestClient client = client(true, server);
        server[0].expect(requestTo(URL)).andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer s2s-token"))
                .andRespond(withSuccess());

        client.get().uri(URL).retrieve().toBodilessEntity();
        server[0].verify();
    }

    @Test
    @DisplayName("Có token người dùng ⇒ vẫn chuyển tiếp token người dùng, không thay bằng token service")
    void userTokenWins() {
        MockHttpServletRequest incoming = new MockHttpServletRequest();
        incoming.addHeader(HttpHeaders.AUTHORIZATION, "Bearer user-token");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(incoming));
        MockRestServiceServer[] server = new MockRestServiceServer[1];
        RestClient client = client(true, server);
        server[0].expect(requestTo(URL)).andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer user-token"))
                .andRespond(withSuccess());

        client.get().uri(URL).retrieve().toBodilessEntity();
        server[0].verify();
    }

    @Test
    @DisplayName("Tắt cờ (mặc định) ⇒ hành vi cũ: không token người dùng thì gọi không Authorization")
    void disabledKeepsOldBehaviour() {
        MockRestServiceServer[] server = new MockRestServiceServer[1];
        RestClient client = client(false, server);
        server[0].expect(requestTo(URL)).andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
                .andRespond(withSuccess());

        client.get().uri(URL).retrieve().toBodilessEntity();
        server[0].verify();
    }
}
