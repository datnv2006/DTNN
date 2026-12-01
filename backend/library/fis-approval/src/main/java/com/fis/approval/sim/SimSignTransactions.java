package com.fis.approval.sim;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Tạo giao dịch ký SIM (ĐT §7.4) THAY trình duyệt: PDF lấy từ chính {@code CURRENT_FILE_KEY} của hồ sơ, không bao giờ
 * từ client (đóng R-H1: client không còn đưa được văn bản khác để ký rồi gắn vào hồ sơ này). Gọi sign-service bằng token
 * của người dùng; trả nguyên status + body của sign-service (201/200 giao dịch, hoặc problem+json) để FE hỏi định kỳ như cũ.
 *
 * <p>KHÔNG {@code @Transactional}: {@link SimSignFlow#prepare} tự mở transaction ngắn kiểm quyền/hình thức ký, lời gọi
 * mạng sau đó nằm ngoài transaction DB và khoá dòng. Không log PIN, token, nội dung tệp.</p>
 */
@Service
@RequiredArgsConstructor
public class SimSignTransactions {

    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("[A-Za-z0-9._:-]{8,100}");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final SimSignEndpoint endpoint;
    private final SimSignClient client;
    private final SimSignFiles files;

    /**
     * @param idempotencyKey header {@code Idempotency-Key} của FE (ĐT §6.3: 8-100 ký tự {@code [A-Za-z0-9._:-]})
     * @param pin            header {@code X-Sim-Pin}: bắt buộc 4-8 chữ số khi PIN nhập trên web, chỉ chuyển tiếp khi
     *                       {@code HEADER_TEMPLATE} khai {@code ${pin}}; còn lại bị bỏ
     */
    public SimSignClient.Upstream create(SimSignFlow flow, Long id, SimSignCreateRequest request, String idempotencyKey,
                                         String pin) {
        endpoint.requireEnabled();
        SimSignContext ctx = flow.prepare(id);
        if (idempotencyKey == null || !IDEMPOTENCY_KEY.matcher(idempotencyKey).matches()) {
            throw new SimSignException(HttpStatus.BAD_REQUEST, "SIM_BAD_IDEMPOTENCY_KEY", "approval.sim.badIdempotencyKey");
        }
        if (request == null) {
            throw new SimSignException(HttpStatus.BAD_REQUEST, "SIM_BAD_APPEARANCE", "approval.sim.badAppearance");
        }
        request.validate();
        // Không PIN thì bản giả tự xác nhận sau vài giây ⇒ chặn trước khi chuyển bất cứ gì.
        endpoint.requirePinIfOnWeb(pin);
        byte[] pdf = SimSignSource.pdf(files, ctx);

        String boundary = "dtnn-" + UUID.randomUUID();
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Idempotency-Key", idempotencyKey);
        headers.put("Content-Type", "multipart/form-data; boundary=" + boundary);
        headers.put("Accept", "application/json");
        headers.putAll(endpoint.extraHeaders(pin));
        byte[] body = multipart(boundary, requestJson(ctx, request), SimSignSource.fileName(ctx), pdf);
        return client.forward("POST", "/transactions", headers, body, SimSignClient.MAX_JSON_BYTES);
    }

    private String requestJson(SimSignContext ctx, SimSignCreateRequest r) {
        ObjectNode root = JSON.createObjectNode();
        root.put("provider", "VGCA_SIM");
        root.put("sourceSystem", endpoint.sourceSystem());
        root.put("sourceRef", ctx.sourceRef());
        root.put("description", SimSignSource.description(ctx));
        ObjectNode appearance = JSON.createObjectNode();
        appearance.put("visible", true);
        appearance.put("page", r.page());
        ArrayNode rect = appearance.putArray("rect");
        r.rect().forEach(rect::add);
        appearance.put("templateId", r.templateId());
        ObjectNode doc = JSON.createObjectNode();
        doc.put("fileName", SimSignSource.fileName(ctx));
        doc.set("appearance", appearance);
        root.putArray("documents").add(doc);
        return root.toString();
    }

    /** {@code fileName} do BE sinh (ASCII {@code [A-Za-z0-9._-]}) nên đặt thẳng vào header phần, không cần thoát. */
    private static byte[] multipart(String boundary, String requestJson, String fileName, byte[] pdf) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(pdf.length + 1024);
        write(out, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"request\"\r\n"
                + "Content-Type: application/json\r\n\r\n" + requestJson + "\r\n");
        write(out, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"files\"; filename=\"" + fileName
                + "\"\r\nContent-Type: application/pdf\r\n\r\n");
        out.writeBytes(pdf);
        write(out, "\r\n--" + boundary + "--\r\n");
        return out.toByteArray();
    }

    private static void write(ByteArrayOutputStream out, String s) {
        out.writeBytes(s.getBytes(StandardCharsets.UTF_8));
    }
}
