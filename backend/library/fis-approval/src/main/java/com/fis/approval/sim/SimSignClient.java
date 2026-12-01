package com.fis.approval.sim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Gọi sign-service (ĐT §7) bằng TOKEN CỦA CHÍNH NGƯỜI DÙNG (chuyển tiếp header {@code Authorization} của request đang xử
 * lý, ĐT §8.2) — KHÔNG đi qua fis-integration (đồng bộ, không multipart/nhị phân, không chuyển token, thử lại cả timeout).
 *
 * <p>Chỉ gọi tới {@link SimSignEndpoint#baseUrl()}, không follow redirect (ĐT §12.6): 3xx coi là lỗi. 401/403/5xx từ
 * sign-service đổi thành 502 để FE không đăng xuất người dùng (ĐT §8.2, §12.7). Không log token, header, nội dung tệp.</p>
 */
@Slf4j
@Component
public class SimSignClient {

    /** Phản hồi sign-service đã chuẩn hoá cho proxy: {@code status} đã đổi 401/403/3xx/5xx → 502. */
    public record Upstream(int status, String contentType, String contentDisposition, String cacheControl,
                           byte[] body) {

        /** Trả nguyên status + body + Content-Type/Content-Disposition cho FE (Cache-Control mặc định no-store). */
        public ResponseEntity<byte[]> toResponse() {
            HttpHeaders out = new HttpHeaders();
            putIfPresent(out, HttpHeaders.CONTENT_TYPE, contentType);
            putIfPresent(out, HttpHeaders.CONTENT_DISPOSITION, contentDisposition);
            out.set(HttpHeaders.CACHE_CONTROL, cacheControl == null ? "no-store" : cacheControl);
            return ResponseEntity.status(status).headers(out).body(body);
        }

        private static void putIfPresent(HttpHeaders headers, String name, String value) {
            if (value != null && !value.isBlank()) {
                headers.set(name, value);
            }
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Upstream(int st, String ct, String cd, String cc, byte[] b) && status == st
                    && Objects.equals(contentType, ct) && Objects.equals(contentDisposition, cd)
                    && Objects.equals(cacheControl, cc) && Arrays.equals(body, b);
        }

        @Override
        public int hashCode() {
            return 31 * Objects.hash(status, contentType, contentDisposition, cacheControl) + Arrays.hashCode(body);
        }

        /** Không in nội dung body (có thể là PDF/JSON nhạy cảm) — chỉ độ dài. */
        @Override
        public String toString() {
            return "Upstream[status=" + status + ", contentType=" + contentType + ", contentDisposition="
                    + contentDisposition + ", cacheControl=" + cacheControl + ", bodyLength="
                    + (body == null ? 0 : body.length) + "]";
        }
    }

    static final int MAX_JSON_BYTES = 2 * 1024 * 1024;
    static final int MAX_PDF_BYTES = 26 * 1024 * 1024;
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(40);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> BODY_METHODS = Set.of("POST", "PUT", "PATCH");

    private final SimSignEndpoint endpoint;
    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public SimSignClient(SimSignEndpoint endpoint) {
        this.endpoint = endpoint;
    }

    /** ĐT §7.5. 404 = giao dịch không có / không của người này. */
    public JsonNode getTransaction(String transactionId) {
        Upstream r = exchange("GET", "/transactions/" + transactionId, Map.of(), null, MAX_JSON_BYTES, true);
        try {
            return JSON.readTree(r.body());
        } catch (IOException e) {
            throw badGateway("SIM_BAD_RESPONSE", "approval.sim.badResponse");
        }
    }

    /** ĐT §7.8: PDF đã ký — chỉ người tạo, chỉ khi COMPLETED. */
    public byte[] downloadSigned(String transactionId, String docCode) {
        return exchange("GET", "/transactions/" + transactionId + "/documents/" + docCode + "/content", Map.of(),
                null, MAX_PDF_BYTES, true).body();
    }

    /**
     * Chuyển tiếp nguyên văn cho proxy. {@code pathAndQuery} bắt đầu bằng {@code /} và ĐÃ qua {@link SimSignPaths}.
     * Lỗi 4xx nghiệp vụ trả nguyên (FE đọc {@code detail}); 401/403/3xx/5xx → 502 giữ nguyên body.
     */
    public Upstream forward(String method, String pathAndQuery, Map<String, String> headers, byte[] body,
                            int maxResponse) {
        return exchange(method, pathAndQuery, headers, body, maxResponse, false);
    }

    private Upstream exchange(String method, String pathAndQuery, Map<String, String> headers, byte[] body,
                              int maxResponse, boolean failOnError) {
        String auth = currentAuthorization();
        HttpRequest.Builder b;
        try {
            b = HttpRequest.newBuilder(URI.create(endpoint.baseUrl() + pathAndQuery)).timeout(READ_TIMEOUT)
                    .header("Authorization", auth);
            headers.forEach(b::header);
            boolean withBody = BODY_METHODS.contains(method) && body != null;
            b.method(method, withBody ? HttpRequest.BodyPublishers.ofByteArray(body)
                    : HttpRequest.BodyPublishers.noBody());
        } catch (IllegalArgumentException e) {
            throw new SimSignException(HttpStatus.BAD_REQUEST, "SIM_BAD_REQUEST", "approval.sim.badRequest");
        }
        HttpResponse<byte[]> res;
        try {
            res = http.send(b.build(), new CappedBodyHandler(maxResponse));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw badGateway("SIM_UNREACHABLE", "approval.sim.unreachable");
        } catch (IOException e) {
            // JDK bọc lỗi của BodySubscriber trong một IOException mới ⇒ xét cả chuỗi nguyên nhân.
            if (e instanceof CappedBodyHandler.TooLargeException || e.getCause() instanceof CappedBodyHandler.TooLargeException) {
                throw badGateway("SIM_TOO_LARGE", "approval.sim.tooLarge");
            }
            log.warn("Gọi sign-service {} lỗi: {}", method, e.getClass().getSimpleName());
            throw badGateway("SIM_UNREACHABLE", "approval.sim.unreachable");
        }
        return toUpstream(res, failOnError);
    }

    private Upstream toUpstream(HttpResponse<byte[]> res, boolean failOnError) {
        int status = res.statusCode();
        boolean authOrServer = status == 401 || status == 403 || status >= 500 || (status >= 300 && status < 400);
        if (authOrServer) {
            log.warn("sign-service trả {}", status);
        }
        if (failOnError && status >= 300) {
            throw failure(status, res.body());
        }
        int outStatus = authOrServer ? HttpStatus.BAD_GATEWAY.value() : status;
        return new Upstream(outStatus, header(res, "Content-Type"), header(res, "Content-Disposition"),
                header(res, "Cache-Control"), res.body());
    }

    /** 404 → 404; 400/409/429 mang theo {@code detail} của sign-service (400 đổi 409); còn lại → 502. */
    private SimSignException failure(int status, byte[] body) {
        if (status == 404) {
            return new SimSignException(HttpStatus.NOT_FOUND, "SIM_TRANSACTION_NOT_FOUND",
                    "approval.sim.transactionNotFound");
        }
        if (status == 400 || status == 409 || status == 429) {
            String detail = detailOf(body);
            HttpStatus mapped = HttpStatus.valueOf(status == 400 ? 409 : status);
            return detail.isEmpty()
                    ? new SimSignException(mapped, "SIM_REJECTED", "approval.sim.rejectedGeneric")
                    : new SimSignException(mapped, "SIM_REJECTED", "approval.sim.rejected", detail);
        }
        if (status == 401 || status == 403) {
            return badGateway("SIM_AUTH_FAILED", "approval.sim.authFailed");
        }
        return badGateway("SIM_UPSTREAM_ERROR", "approval.sim.upstreamError");
    }

    private static String detailOf(byte[] body) {
        try {
            JsonNode d = JSON.readTree(body).path("detail");
            if (d.isTextual() && !d.asText().isBlank()) {
                String text = d.asText().replaceAll("\\p{Cntrl}", " ").trim();
                return text.length() > 300 ? text.substring(0, 300) : text;
            }
        } catch (IOException ignored) {
            // body không phải JSON — dùng câu mặc định
        }
        return "";
    }

    private static String header(HttpResponse<?> res, String name) {
        return res.headers().firstValue(name).orElse(null);
    }

    private static SimSignException badGateway(String code, String messageKey) {
        return new SimSignException(HttpStatus.BAD_GATEWAY, code, messageKey);
    }

    private static String currentAuthorization() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        String auth = attrs instanceof ServletRequestAttributes sra ? sra.getRequest().getHeader("Authorization") : null;
        if (auth == null || auth.isBlank()) {
            throw new SimSignException(HttpStatus.UNAUTHORIZED, "SIM_NO_TOKEN", "approval.sim.noToken");
        }
        return auth;
    }
}
