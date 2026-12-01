package com.fis.notify.sender;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.core.helper.RestClientHelper;
import com.fis.notify.config.properties.NotifyProperties;
import com.fis.notify.service.ClientAppCredentialCipher;
import com.fis.notify.service.NotifyClientAppRouter.Route;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Gọi FCM HTTP v1 ({@code POST /v1/projects/{id}/messages:send}) cho MỘT token.
 *
 * <p><b>Vì sao không qua {@code fis-integration}/{@code ITG_ENDPOINT} như SMS:</b> FCM v1 cần
 * access token OAuth2 ký từ service account, sống 1 giờ. {@code fis-integration} chỉ có auth
 * {@code NONE/BASIC/BEARER/API_KEY} với credential tĩnh — dán access token vào {@code BEARER} thì
 * 1 giờ sau chết. Ở đây {@code google-auth-library} lo ký + tự làm mới; HTTP vẫn đi qua
 * {@link RestClientHelper} dùng chung (có Logbook ⇒ request thô vào {@code http_exchange_log}).
 *
 * <p><b>Credential theo TỪNG app</b> ({@code NTF_CLIENT_APP.FCM_CREDENTIAL_ENC}), không còn một khoá
 * toàn cục ở env: mỗi app di động có project Firebase riêng. {@link GoogleCredentials} dựng lười, cache
 * theo {@code appCode}; cache nhớ cả chuỗi mã hoá đã dùng để dựng, nên app đổi credential (kể cả ở pod
 * khác) là tự dựng lại — {@link #evict} chỉ để dọn bộ nhớ khi app bị ngừng/sửa.
 *
 * <p><b>Thiếu/hỏng credential KHÔNG làm sập service</b> — trả {@link Result} lỗi cho đúng thiết bị đó
 * (kèm lý do đọc được ở màn tra log), các app khác vẫn gửi bình thường.
 *
 * <p><b>Ngắt mạch khi không tới được Google</b>: lượt gửi chạy trên thread listener Rabbit DUY
 * NHẤT, cùng lô với EMAIL/SMS. Tường lửa nuốt gói tin mà mỗi máy chờ hết timeout thì lô 500 người
 * vượt {@code consumer_timeout} ⇒ Rabbit requeue ⇒ EMAIL/SMS gửi lần hai. Lỗi tầng mạng ⇒ ngắt
 * {@value #CIRCUIT_OPEN_MS} ms, các lượt trong lúc ngắt trả {@code CIRCUIT_OPEN} ngay.
 * Lượt làm mới access token (1 lần/giờ) đi qua google-http-client với timeout mặc định 20s của nó —
 * không chỉnh được qua transport factory vì timeout đặt theo từng request; ngắt mạch chặn lặp lại.
 *
 * @since 2026-10-12
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FcmClient {

    static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    static final long CIRCUIT_OPEN_MS = 60_000;
    /** FCM giới hạn payload ~4KB; nội dung thông báo hệ điều hành cũng chỉ hiện vài dòng. */
    static final int MAX_BODY_CHARS = 1000;

    static final String ERR_NO_CREDENTIAL = "NO_CREDENTIAL";
    static final String ERR_BAD_CREDENTIAL = "BAD_CREDENTIAL";

    private final NotifyProperties properties;
    private final RestClientHelper http;
    private final ObjectMapper objectMapper;
    private final ClientAppCredentialCipher cipher;

    private final Map<String, AppCredential> credentialCache = new ConcurrentHashMap<>();
    private volatile long circuitOpenUntil;

    /** Kết quả một lượt gửi. {@code invalidToken} = FCM nói token không còn dùng được, nên xoá. */
    public record Result(boolean success, int httpStatus, String errorCode, String raw, boolean invalidToken) {
    }

    /** Credential đã dựng (hoặc lý do dựng hỏng) cho một app, kèm chuỗi mã hoá làm nguồn để biết khi nào lỗi thời. */
    private record AppCredential(String source, GoogleCredentials credentials, String projectId, String error) {
    }

    /** Bỏ credential đã cache của app — gọi khi app bị sửa/ngừng. */
    public void evict(String appCode) {
        if (appCode != null) {
            credentialCache.remove(appCode);
        }
    }

    /**
     * Gửi một message. Không bao giờ ném — lỗi mạng/token/HTTP đều thành {@link Result}.
     *
     * @param app  app đích — quyết định credential và project Firebase dùng để gửi
     * @param data dữ liệu đi kèm cho app (FCM chỉ nhận giá trị chuỗi)
     */
    public Result send(Route app, String token, String title, String body, Map<String, String> data) {
        if (!app.hasCredential()) {
            return new Result(false, 0, ERR_NO_CREDENTIAL, "App '" + app.appCode()
                    + "' chưa khai credential Firebase (NTF_CLIENT_APP.FCM_CREDENTIAL_ENC)", false);
        }
        if (System.currentTimeMillis() < circuitOpenUntil) {
            return new Result(false, 0, "CIRCUIT_OPEN", "Tạm ngắt gọi FCM sau lỗi mạng — thử lại sau", false);
        }
        AppCredential cred = credentialOf(app);
        if (cred.credentials() == null) {
            return new Result(false, 0, ERR_BAD_CREDENTIAL, cred.error(), false);
        }
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("token", token);
        message.put("notification", Map.of("title", nz(title), "body", truncate(nz(body))));
        if (data != null && !data.isEmpty()) {
            message.put("data", data);
        }
        message.put("android", Map.of("priority", "HIGH"));
        String url = properties.getMobile().getFcm().getBaseUrl() + "/v1/projects/" + cred.projectId() + "/messages:send";
        try {
            cred.credentials().refreshIfExpired();
            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(cred.credentials().getAccessToken().getTokenValue());
            headers.setContentType(MediaType.APPLICATION_JSON);
            ResponseEntity<String> res = http.postEntity(url, headers, null, null,
                    Map.of("message", message), String.class);
            // Không tin "không ném = thành công": rest.client.non-error-statuses có thể cho 4xx lọt qua.
            boolean ok = res.getStatusCode().is2xxSuccessful();
            return new Result(ok, res.getStatusCode().value(), ok ? null : errorCode(res.getBody()), res.getBody(), false);
        } catch (RestClientResponseException ex) {
            String raw = ex.getResponseBodyAsString();
            String code = errorCode(raw);
            // CHỈ UNREGISTERED. 404 trần (sai base-url, proxy) hay 400 (payload sai) mà xoá token
            // là xoá sạch thiết bị của MỌI người nhận, không ai biết.
            return new Result(false, ex.getStatusCode().value(), code, raw, "UNREGISTERED".equals(code));
        } catch (IOException | RuntimeException ex) {
            circuitOpenUntil = System.currentTimeMillis() + CIRCUIT_OPEN_MS;
            log.error("Kênh MOBILE: gọi FCM lỗi mạng, ngắt {} ms: {}", CIRCUIT_OPEN_MS, ex.toString());
            return new Result(false, 0, "CALL_FAILED", ex.getClass().getSimpleName(), false);
        }
    }

    /**
     * {@code error.details[].errorCode} (FcmError: UNREGISTERED, SENDER_ID_MISMATCH...), thiếu thì
     * {@code error.status} (INVALID_ARGUMENT, PERMISSION_DENIED...).
     */
    String errorCode(String raw) {
        try {
            JsonNode err = objectMapper.readTree(raw).path("error");
            for (JsonNode d : err.path("details")) {
                if (d.hasNonNull("errorCode")) {
                    return d.get("errorCode").asText();
                }
            }
            return err.path("status").asText(null);
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private static String projectId(Route app, GoogleCredentials gc) {
        if (StringUtils.hasText(app.fcmProjectId())) {
            return app.fcmProjectId();
        }
        return gc instanceof ServiceAccountCredentials sa ? sa.getProjectId() : null;
    }

    /**
     * Dựng (hoặc lấy từ cache) credential của app. Hỏng cũng được cache — giải mã PBE 100k vòng lặp lại
     * cho MỖI thiết bị của một app hỏng là phí; app sửa credential thì chuỗi nguồn đổi nên tự dựng lại.
     */
    private AppCredential credentialOf(Route app) {
        AppCredential cached = credentialCache.get(app.appCode());
        if (cached != null && cached.source().equals(app.credentialEnc())) {
            return cached;
        }
        AppCredential built;
        try {
            GoogleCredentials gc = loadCredentials(cipher.decrypt(app.credentialEnc()));
            String pid = projectId(app, gc);
            built = StringUtils.hasText(pid)
                    ? new AppCredential(app.credentialEnc(), gc, pid, null)
                    : new AppCredential(app.credentialEnc(), null, null, "Credential của app '"
                            + app.appCode() + "' không có project_id");
        } catch (IOException | RuntimeException ex) {
            // Cố ý không ném, và chỉ log TÊN lớp lỗi: message của parser có thể trích đoạn khoá bí mật.
            log.error("Kênh MOBILE: credential FCM của app {} không dùng được ({})", app.appCode(), ex.getClass().getSimpleName());
            built = new AppCredential(app.credentialEnc(), null, null, "Credential của app '" + app.appCode()
                    + "' không đọc được (giải mã hoặc JSON lỗi): " + ex.getClass().getSimpleName());
        }
        credentialCache.put(app.appCode(), built);
        return built;
    }

    /**
     * JSON service account → credential có scope FCM. Tách ra để test thay bằng credential có sẵn access
     * token (không gọi mạng tới Google).
     *
     * <p>{@code ServiceAccountCredentials}, KHÔNG {@code GoogleCredentials.fromStream}: cái sau nhận cả
     * loại external_account — credential_source của nó chạy được lệnh/gọi URL tuỳ ý.
     */
    GoogleCredentials loadCredentials(String json) throws IOException {
        return ServiceAccountCredentials.fromStream(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)))
                .createScoped(List.of(SCOPE));
    }

    private static String truncate(String s) {
        return s.length() <= MAX_BODY_CHARS ? s : s.substring(0, MAX_BODY_CHARS - 1) + "…";
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
