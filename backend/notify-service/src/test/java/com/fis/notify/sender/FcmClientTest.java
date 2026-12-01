package com.fis.notify.sender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.util.Date;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.core.helper.RestClientHelper;
import com.fis.notify.config.properties.NotifyProperties;
import com.fis.notify.service.ClientAppCredentialCipher;
import com.fis.notify.service.NotifyClientAppRouter.Route;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;

/** Hợp đồng HTTP với FCM v1 + nhận diện token chết. */
class FcmClientTest {

    private static final String URL = "https://fcm.googleapis.com/v1/projects/p1/messages:send";
    private static final String UNREGISTERED = """
            {"error":{"code":404,"message":"Requested entity was not found.","status":"NOT_FOUND",
             "details":[{"@type":"type.googleapis.com/google.firebase.fcm.v1.FcmError","errorCode":"UNREGISTERED"}]}}""";

    private static final Route APP = new Route("APP_A", "App A", "MOBILE", "dtnn://", "p1", "ENC-1");

    private MockRestServiceServer server;
    private ClientAppCredentialCipher cipher;
    private FcmClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        cipher = mock(ClientAppCredentialCipher.class);
        when(cipher.decrypt(any())).thenAnswer(inv -> "json-of-" + inv.getArgument(0));
        // Thay bước đọc file service account bằng credential có sẵn access token: không gọi mạng tới Google.
        client = new FcmClient(new NotifyProperties(), new RestClientHelper(builder.build()), new ObjectMapper(),
                cipher) {
            @Override
            GoogleCredentials loadCredentials(String json) {
                return GoogleCredentials.create(new AccessToken("tok-abc", Date.from(Instant.now().plusSeconds(3600))));
            }
        };
    }

    @Test
    @DisplayName("App chưa có credential -> NO_CREDENTIAL ngay, không gọi HTTP, không giải mã")
    void app_chua_co_credential() {
        FcmClient.Result r = client.send(new Route("APP_X", "X", "MOBILE", "x://", "p1", null), "t", "T", "B", Map.of());

        assertThat(r.success()).isFalse();
        assertThat(r.errorCode()).isEqualTo(FcmClient.ERR_NO_CREDENTIAL);
        assertThat(r.raw()).contains("APP_X");
        verify(cipher, never()).decrypt(any());
        server.verify();
    }

    @Test
    @DisplayName("Credential hỏng -> BAD_CREDENTIAL, không ném, và lỗi được cache (giải mã đúng 1 lần)")
    void credential_hong() {
        FcmClient bad = new FcmClient(new NotifyProperties(), null, new ObjectMapper(), cipher) {
            @Override
            GoogleCredentials loadCredentials(String json) throws java.io.IOException {
                throw new java.io.IOException("private_key sai");
            }
        };

        FcmClient.Result first = bad.send(APP, "t", "T", "B", Map.of());
        FcmClient.Result second = bad.send(APP, "t2", "T", "B", Map.of());

        assertThat(first.errorCode()).isEqualTo(FcmClient.ERR_BAD_CREDENTIAL);
        assertThat(second.errorCode()).isEqualTo(FcmClient.ERR_BAD_CREDENTIAL);
        assertThat(first.raw()).contains("APP_A").doesNotContain("private_key");
        verify(cipher, times(1)).decrypt("ENC-1");
    }

    @Test
    @DisplayName("Credential cache theo app: gửi nhiều máy chỉ giải mã 1 lần; đổi credential ở DB -> tự dựng lại; evict -> dựng lại")
    void cache_theo_app() {
        server.expect(ExpectedCount.times(4), requestTo(URL)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        client.send(APP, "a", "T", "B", Map.of());
        client.send(APP, "b", "T", "B", Map.of());
        verify(cipher, times(1)).decrypt("ENC-1");

        client.send(new Route("APP_A", "App A", "MOBILE", "dtnn://", "p1", "ENC-2"), "c", "T", "B", Map.of());
        verify(cipher).decrypt("ENC-2");

        client.evict("APP_A");
        client.send(new Route("APP_A", "App A", "MOBILE", "dtnn://", "p1", "ENC-2"), "d", "T", "B", Map.of());
        verify(cipher, times(2)).decrypt("ENC-2");
    }

    @Test
    @DisplayName("Mỗi app gọi đúng project Firebase của nó (đường dẫn /v1/projects/{id}/...)")
    void moi_app_mot_project() {
        server.expect(requestTo("https://fcm.googleapis.com/v1/projects/proj-b/messages:send"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        FcmClient.Result r = client.send(new Route("APP_B", "B", "MOBILE", "b://", "proj-b", "ENC-B"), "t", "T", "B",
                Map.of());

        assertThat(r.success()).isTrue();
        server.verify();
    }

    @Test
    @DisplayName("Gửi thành công: Bearer + message.token/notification/data đúng chỗ")
    void gui_thanh_cong() {
        server.expect(requestTo(URL))
                .andExpect(header("Authorization", "Bearer tok-abc"))
                .andExpect(jsonPath("$.message.token").value("device-1"))
                .andExpect(jsonPath("$.message.notification.title").value("T"))
                .andExpect(jsonPath("$.message.notification.body").value("B"))
                .andExpect(jsonPath("$.message.data.link").value("dtnn://doc/1"))
                .andExpect(jsonPath("$.message.android.priority").value("HIGH"))
                .andRespond(withSuccess("{\"name\":\"projects/p1/messages/1\"}", MediaType.APPLICATION_JSON));

        FcmClient.Result r = client.send(APP, "device-1", "T", "B", Map.of("link", "dtnn://doc/1"));

        assertThat(r.success()).isTrue();
        assertThat(r.raw()).contains("messages/1");
        server.verify();
    }

    @Test
    @DisplayName("404 UNREGISTERED -> invalidToken=true, errorCode lấy từ details")
    void token_chet() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_JSON).body(UNREGISTERED));

        FcmClient.Result r = client.send(APP, "dead", "T", "B", Map.of());

        assertThat(r.success()).isFalse();
        assertThat(r.invalidToken()).isTrue();
        assertThat(r.errorCode()).isEqualTo("UNREGISTERED");
        assertThat(r.httpStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("404 trần (sai base-url/proxy) -> KHÔNG coi là token chết")
    void loi_404_tran_khong_xoa_token() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND).body("<html>Not Found</html>"));

        FcmClient.Result r = client.send(APP, "x", "T", "B", Map.of());

        assertThat(r.success()).isFalse();
        assertThat(r.invalidToken()).isFalse();
    }

    @Test
    @DisplayName("400 INVALID_ARGUMENT -> KHÔNG coi là token chết (payload sai cũng trả 400)")
    void loi_400_khong_xoa_token() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"code\":400,\"status\":\"INVALID_ARGUMENT\"}}"));

        FcmClient.Result r = client.send(APP, "x", "T", "B", Map.of());

        assertThat(r.invalidToken()).isFalse();
        assertThat(r.errorCode()).isEqualTo("INVALID_ARGUMENT");
    }

    @Test
    @DisplayName("Lỗi mạng -> ngắt mạch: lượt sau trả CIRCUIT_OPEN ngay, không gọi HTTP")
    void loi_mang_ngat_mach() {
        server.expect(requestTo(URL)).andRespond(req -> {
            throw new java.net.SocketTimeoutException("connect timed out");
        });

        FcmClient.Result first = client.send(APP, "x", "T", "B", Map.of());
        FcmClient.Result second = client.send(APP, "y", "T", "B", Map.of());

        assertThat(first.errorCode()).isEqualTo("CALL_FAILED");
        assertThat(second.errorCode()).isEqualTo("CIRCUIT_OPEN");
        server.verify(); // đúng 1 request
    }

    @Test
    @DisplayName("Nội dung dài bị cắt còn MAX_BODY_CHARS ký tự")
    void cat_noi_dung_dai() {
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.message.notification.body").value(
                        org.hamcrest.Matchers.hasLength(FcmClient.MAX_BODY_CHARS)))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThat(client.send(APP, "x", "T", "a".repeat(5000), null).success()).isTrue();
    }

    @Test
    @DisplayName("403 PERMISSION_DENIED -> lỗi nhưng KHÔNG coi là token chết")
    void loi_quyen() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"code\":403,\"status\":\"PERMISSION_DENIED\"}}"));

        FcmClient.Result r = client.send(APP, "x", "T", "B", null);

        assertThat(r.invalidToken()).isFalse();
        assertThat(r.errorCode()).isEqualTo("PERMISSION_DENIED");
    }
}
