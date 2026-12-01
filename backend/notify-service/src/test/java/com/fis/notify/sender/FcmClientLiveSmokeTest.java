package com.fis.notify.sender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.core.helper.RestClientHelper;
import com.fis.notify.config.properties.NotifyProperties;
import com.fis.notify.service.ClientAppCredentialCipher;
import com.fis.notify.service.NotifyClientAppRouter.Route;

/**
 * Gọi FCM THẬT bằng credential thật — chỉ chạy khi có biến {@code FCM_SMOKE_CREDENTIALS_FILE}
 * (đường dẫn file JSON service account). CI không đặt biến này nên luôn bỏ qua.
 *
 * <p>Gửi tới token giả: FCM trả 400 INVALID_ARGUMENT nghĩa là ký JWT + lấy access token + gọi API
 * đều đúng (credential sai thì 401/403).
 */
@EnabledIfEnvironmentVariable(named = "FCM_SMOKE_CREDENTIALS_FILE", matches = ".+")
class FcmClientLiveSmokeTest {

    @Test
    @DisplayName("Credential thật: token giả -> 400 INVALID_ARGUMENT (không phải 401/403)")
    void credential_that_goi_duoc_fcm() throws Exception {
        String json = Files.readString(Path.of(System.getenv("FCM_SMOKE_CREDENTIALS_FILE")));
        // Cipher giả: coi "chuỗi mã hoá" chính là JSON — bước mã hoá không phải thứ smoke test này kiểm.
        ClientAppCredentialCipher cipher = mock(ClientAppCredentialCipher.class);
        when(cipher.decrypt(json)).thenReturn(json);
        FcmClient client = new FcmClient(new NotifyProperties(), new RestClientHelper(RestClient.create()),
                new ObjectMapper(), cipher);
        // projectId null: lấy từ project_id trong file, đúng đường code chạy thật.
        Route app = new Route("SMOKE", "smoke", "MOBILE", "smoke://", null, json);

        FcmClient.Result r = client.send(app, "fake-token-smoke", "smoke", "smoke", Map.of());

        assertThat(r.httpStatus()).isEqualTo(400);
        assertThat(r.errorCode()).isEqualTo("INVALID_ARGUMENT");
        assertThat(r.invalidToken()).isFalse();
    }
}
