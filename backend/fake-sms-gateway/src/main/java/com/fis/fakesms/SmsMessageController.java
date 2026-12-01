package com.fis.fakesms;

import java.nio.file.Files;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API của gateway giả.
 *
 * <p>Nhận body JSON BẤT KỲ (mỗi nhà cung cấp đặt tên trường khác nhau, notify dựng body bằng
 * REQUEST_TEMPLATE của điểm kết nối) — số điện thoại lấy từ {@code to|phone|msisdn}, nội dung từ
 * {@code message|content|text}, brandname từ {@code brandname|sender}. Toàn bộ body gốc vẫn được lưu.
 *
 * <p>Phản hồi theo kiểu phổ biến của gateway SMS VN: HTTP 200 + {@code code} trong body.
 * Thành công có {@code data.messageId} ⇒ điểm kết nối khai {@code RESULT_CHECK=$.data.messageId}.
 */
@RestController
@RequestMapping("/api/v1/messages")
public class SmsMessageController {

    private static final DateTimeFormatter ID_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final String FIELD_PHONE = "phone";
    private static final String FIELD_MESSAGE = "message";

    private final SmsOutboxStore store;
    private final FakeSmsProperties props;
    private final AtomicLong seq = new AtomicLong();

    public SmsMessageController(SmsOutboxStore store, FakeSmsProperties props) {
        this.store = store;
        this.props = props;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> send(@RequestBody Map<String, Object> body,
                                                    @RequestHeader HttpHeaders headers) {
        OffsetDateTime now = OffsetDateTime.now(ZoneId.systemDefault());
        String phone = first(body, "to", FIELD_PHONE, "msisdn");
        String message = first(body, FIELD_MESSAGE, "content", "text");
        String messageId = "FAKE-" + now.format(ID_TIME) + "-" + String.format("%06d", seq.incrementAndGet());

        HttpStatus http;
        Map<String, Object> resp = new LinkedHashMap<>();
        String status;
        if (!StringUtils.hasText(phone) || !StringUtils.hasText(message)) {
            http = HttpStatus.BAD_REQUEST;
            status = "REJECTED";
            resp.put("code", 2);
            resp.put(FIELD_MESSAGE, "[GIẢ LẬP] Thiếu số điện thoại (to|phone|msisdn) hoặc nội dung (message|content|text)");
        } else if (endsWith(phone, props.unavailableSuffix())) {
            http = HttpStatus.SERVICE_UNAVAILABLE;
            status = "UNAVAILABLE";
            resp.put("code", 503);
            resp.put(FIELD_MESSAGE, "[GIẢ LẬP] Gateway tạm ngừng (số kết thúc " + props.unavailableSuffix() + ")");
        } else if (endsWith(phone, props.failSuffix())) {
            http = HttpStatus.OK;
            status = "FAILED";
            resp.put("code", 1);
            resp.put(FIELD_MESSAGE, "[GIẢ LẬP] Thuê bao không tồn tại (số kết thúc " + props.failSuffix() + ")");
        } else {
            http = HttpStatus.OK;
            status = "ACCEPTED";
            resp.put("code", 0);
            resp.put(FIELD_MESSAGE, "OK (gateway SMS GIẢ LẬP — không gửi tin thật)");
            resp.put("data", Map.of("messageId", messageId, "status", status));
        }

        Map<String, Object> rec = new LinkedHashMap<>();
        rec.put("receivedAt", now.toString());
        rec.put("messageId", messageId);
        rec.put("status", status);
        rec.put("httpStatus", http.value());
        rec.put(FIELD_PHONE, phone);
        rec.put("brandname", first(body, "brandname", "sender"));
        rec.put(FIELD_MESSAGE, message);
        rec.put("length", message == null ? 0 : message.length());
        rec.put("requestId", headers.getFirst("X-Request-Id"));
        rec.put("auth", authScheme(headers));
        rec.put("body", body);
        store.append(now.toLocalDate(), rec);

        return ResponseEntity.status(http).body(resp);
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String requestId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "200") int limit) {
        LocalDate day = date != null ? date : LocalDate.now(ZoneId.systemDefault());
        List<Map<String, Object>> items = store.read(day, rec ->
                        contains(rec.get(FIELD_PHONE), phone)
                        && contains(rec.get("requestId"), requestId)
                        && contains(rec.get(FIELD_MESSAGE), q),
                Math.clamp(limit, 1, 1000));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("date", day.toString());
        out.put("file", store.file(day).getFileName().toString());
        out.put("count", items.size());
        out.put("items", items);
        return out;
    }

    /** Tải nguyên file JSONL của một ngày. */
    @GetMapping("/file")
    public ResponseEntity<Resource> file(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate day = date != null ? date : LocalDate.now(ZoneId.systemDefault());
        var f = store.file(day);
        if (!Files.exists(f)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + f.getFileName() + "\"")
                .contentType(new MediaType("application", "x-ndjson", java.nio.charset.StandardCharsets.UTF_8))
                .body(new FileSystemResource(f));
    }

    // region Helpers

    private static String first(Map<String, Object> body, String... keys) {
        for (String k : keys) {
            Object v = body.get(k);
            if (v != null && StringUtils.hasText(v.toString())) {
                return v.toString();
            }
        }
        return null;
    }

    private static boolean endsWith(String phone, String suffix) {
        return StringUtils.hasText(suffix) && phone.endsWith(suffix);
    }

    private static boolean contains(Object value, String needle) {
        return !StringUtils.hasText(needle)
                || (value != null && value.toString().toLowerCase().contains(needle.trim().toLowerCase()));
    }

    /** Chỉ ghi KIỂU xác thực, không bao giờ ghi bí mật vào file. */
    private static String authScheme(HttpHeaders headers) {
        String auth = headers.getFirst(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(auth)) {
            int sp = auth.indexOf(' ');
            return sp > 0 ? auth.substring(0, sp) : "(có Authorization)";
        }
        return headers.keySet().stream()
                .filter(h -> h.toLowerCase().contains("api-key") || h.toLowerCase().contains("apikey"))
                .findFirst().map(h -> "header " + h).orElse("NONE");
    }

    // endregion
}
