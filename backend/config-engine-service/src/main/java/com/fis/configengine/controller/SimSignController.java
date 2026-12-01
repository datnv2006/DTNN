package com.fis.configengine.controller;

import com.fis.approval.sim.SimSignClient;
import com.fis.approval.sim.SimSignEndpoint;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.sim.SimSignPaths;
import com.fis.approval.sim.SimSignService;
import com.fis.configengine.config.SimSignRawBodyFilter;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ký số SIM: cấu hình cho FE + proxy sang sign-service (ĐT §5 "Cách 2 — chuyển tiếp"), địa chỉ gốc đọc từ dòng
 * {@code ITG_ENDPOINT} {@code SIGN_SIM} thay vì nginx. FE gọi {@code /sim-sign/proxy/<đường ĐT §7>} bằng token của mình;
 * proxy chuyển tiếp CHÍNH token đó, chỉ tới địa chỉ cấu hình sẵn, không follow redirect, không log body/PIN/token.
 *
 * <p>KHÔNG proxy {@code POST /transactions}: giao dịch ký do BE chứng từ tạo (R-H1, xem {@code SimSignTransactions}).</p>
 *
 * <p>Trả THẲNG status + body của sign-service (không bọc envelope — FE dùng lại mã mẫu ĐT). 401/403/3xx/5xx của
 * sign-service đổi thành 502 để FE không đăng xuất người dùng (ĐT §12.7).</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/sim-sign")
@Tag(name = "SimSignController", description = "Ký số SIM: cấu hình + proxy sang sign-service")
public class SimSignController {

    static final String PROXY_PREFIX = "/sim-sign/proxy/";
    /** Thân yêu cầu tối đa (PDF 20 MB + phần JSON của multipart), ĐT §5. */
    static final int MAX_BODY = 25 * 1024 * 1024;
    static final int MAX_RESPONSE = 26 * 1024 * 1024;
    private static final String CREATE_TRANSACTION = "/transactions";
    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("[A-Za-z0-9._:-]{1,100}");

    private final SimSignService simSignService;
    private final SimSignEndpoint endpoint;
    private final SimSignClient client;

    @GetMapping("/config")
    @Operation(summary = "Ký số SIM có bật không, có nhập PIN trên web không")
    public ResponseEntity<Object> config() {
        return ResponseBuilder.ok(simSignService.config());
    }

    @RequestMapping(value = "/proxy/**", method = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT,
            RequestMethod.DELETE})
    @Operation(summary = "Chuyển tiếp tới sign-service (ĐT §7) bằng token của người dùng",
            description = "Chỉ các đường: signer-profile, signature-templates, transactions, verify, admin/signer-profiles. "
                    + "SIM tắt = 404.")
    public ResponseEntity<byte[]> proxy(HttpServletRequest request) throws IOException {
        endpoint.requireEnabled();
        String uri = request.getRequestURI();
        String rawPath = uri.substring(uri.indexOf(PROXY_PREFIX) + PROXY_PREFIX.length());
        String target = SimSignPaths.validate(rawPath, request.getQueryString());
        String method = request.getMethod();
        if ("POST".equals(method) && CREATE_TRANSACTION.equals(path(target))) {
            // Chỉ BE tạo giao dịch (POST <chứng từ>/{id}/sim-sign/transactions): lấy PDF từ hồ sơ, không nhận PDF của trình
            // duyệt (R-H1). Proxy chỉ còn đọc/huỷ giao dịch, hồ sơ chữ ký, mẫu, verify, admin.
            throw new SimSignException(HttpStatus.METHOD_NOT_ALLOWED, "SIM_CREATE_VIA_DOCUMENT",
                    "approval.sim.createViaDocument");
        }
        byte[] body = hasBody(method) ? readBody(request) : null;

        SimSignClient.Upstream res = client.forward(method, target, forwardHeaders(request), body, MAX_RESPONSE);

        return res.toResponse();
    }

    /** Chỉ chuyển 4 header của ĐT §5 + header mở rộng theo cấu hình; mọi header khác (Cookie, Origin…) bị bỏ. */
    private Map<String, String> forwardHeaders(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        String idem = request.getHeader("Idempotency-Key");
        if (idem != null && !idem.isBlank()) {
            if (!IDEMPOTENCY_KEY.matcher(idem).matches()) {
                throw new SimSignException(HttpStatus.BAD_REQUEST, "SIM_BAD_REQUEST", "approval.sim.badRequest");
            }
            headers.put("Idempotency-Key", idem);
        }
        String contentType = (String) request.getAttribute(SimSignRawBodyFilter.REAL_CONTENT_TYPE);
        if (contentType == null) {
            contentType = request.getContentType();
        }
        putIfPresent(headers, HttpHeaders.CONTENT_TYPE, contentType);
        putIfPresent(headers, HttpHeaders.ACCEPT, request.getHeader(HttpHeaders.ACCEPT));
        // PIN chỉ đi tiếp khi cấu hình khai ${pin} (sign-service giả); bên thứ 3 không bao giờ nhận PIN từ web.
        headers.putAll(endpoint.extraHeaders(request.getHeader("X-Sim-Pin")));
        return headers;
    }

    private static String path(String target) {
        int q = target.indexOf('?');
        return q < 0 ? target : target.substring(0, q);
    }

    private static boolean hasBody(String method) {
        return "POST".equals(method) || "PUT".equals(method);
    }

    private static byte[] readBody(HttpServletRequest request) throws IOException {
        if (request.getContentLengthLong() > MAX_BODY) {
            throw tooLarge();
        }
        try (InputStream in = request.getInputStream()) {
            byte[] body = in.readNBytes(MAX_BODY + 1);
            if (body.length > MAX_BODY) {
                throw tooLarge();
            }
            return body;
        }
    }

    private static SimSignException tooLarge() {
        return new SimSignException(HttpStatus.PAYLOAD_TOO_LARGE, "SIM_BODY_TOO_LARGE", "approval.sim.bodyTooLarge");
    }

    private static void putIfPresent(Map<String, String> map, String name, String value) {
        if (value != null && !value.isBlank()) {
            map.put(name, value);
        }
    }
}
