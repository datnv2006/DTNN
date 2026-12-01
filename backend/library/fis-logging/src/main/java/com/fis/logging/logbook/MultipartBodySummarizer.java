package com.fis.logging.logbook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import lombok.extern.slf4j.Slf4j;
import org.zalando.logbook.ForwardingHttpRequest;
import org.zalando.logbook.HttpRequest;

import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Dựng lại body của request {@code multipart/form-data} GỌI VÀO service để ghi log: trường text giữ
 * nguyên giá trị, trường file chỉ ghi tên/cỡ/loại.
 *
 * <p>Vì sao cần: Logbook <b>cố ý không đệm</b> body multipart — đệm là đọc cạn luồng vào, Tomcat hết
 * gì để tách part — và thay cả body bằng chữ {@code <multipart>} ({@code BodyReplacers.multipart()}).
 * Kết quả: log các màn Thêm/Sửa có đính kèm không có lấy một trường nào (tester báo 13/10/2026).
 *
 * <p>Cách lấy: lần qua chuỗi {@link ForwardingHttpRequest#delegate()} tới {@code RemoteRequest} —
 * chính là {@link HttpServletRequest} — rồi đọc {@link HttpServletRequest#getParts()}.
 *
 * <p>⚠️ PHẢI gọi ở pha REQUEST (trước controller), KHÔNG ở pha response: sau controller Spring
 * {@code cleanupMultipart()} đã xoá file tạm của mọi part có tên file (Spring Boot để
 * {@code file-size-threshold=0} nên chúng đều nằm trên đĩa) — đọc lúc đó là
 * {@code FileNotFoundException}, kể cả part JSON {@code blob}. Gọi sớm thì Tomcat tách part một
 * lần rồi GIỮ LẠI, Spring dùng lại đúng kết quả đó; lỗi tách (vượt cỡ) cũng được Tomcat giữ và ném
 * lại cho Spring như cũ. Điều kiện: Logbook filter ({@code LOWEST_PRECEDENCE}) chạy SAU
 * {@code CharacterEncodingFilter}, nên Tomcat giải mã trường text bằng UTF-8 như bình thường.
 *
 * <p>Trường có tên nằm trong {@code maskedNames} (không phân biệt hoa thường) bị thay bằng
 * {@code replacement} — cùng danh sách che của {@code logbook.obfuscate}, vì Logbook chỉ che form
 * urlencoded và JSON, không che được phần text của multipart.
 *
 * <p>Lượt GỌI RA (RestClient) không đi qua đây: request đó không phải {@link HttpServletRequest}.
 */
@Slf4j
public final class MultipartBodySummarizer {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String MULTIPART = "multipart/";

    /**
     * Part có tên file nhưng là dữ liệu chữ — FE hay gửi JSON dạng {@code Blob} (tên file
     * {@code blob}) kèm file đính kèm. Giữ nội dung như trường text.
     */
    private static final List<String> TEXT_PART_TYPES = List.of("application/json", "text/plain");

    private final Set<String> maskedNames;
    private final String replacement;

    public MultipartBodySummarizer(Collection<String> maskedNames, String replacement) {
        this.maskedNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        this.maskedNames.addAll(maskedNames);
        this.replacement = replacement;
    }

    /**
     * @return JSON {@code {"fields":{...},"files":[...]}}; {@code null} nếu không phải request
     * multipart gọi vào, không tách được part nào, hoặc đọc part lỗi (giữ nguyên body Logbook đã ghi).
     */
    public String summarize(HttpRequest request) {
        HttpServletRequest servlet = unwrap(request);
        if (servlet == null || !isMultipart(servlet.getContentType())) {
            return null;
        }
        try {
            Charset charset = resolveCharset(servlet.getCharacterEncoding());
            Map<String, Object> fields = new LinkedHashMap<>();
            List<Map<String, Object>> files = new ArrayList<>();
            for (Part part : servlet.getParts()) {
                if (isFile(part)) {
                    files.add(describeFile(part));
                } else {
                    addField(fields, part.getName(), mask(part.getName(), readText(part, charset)));
                }
            }
            if (fields.isEmpty() && files.isEmpty()) {
                // Luồng vào đã bị đọc cạn trước đó (vd api-gateway chuyển tiếp nguyên body) ⇒ không
                // tách được gì. Ghi {} là nói dối "form rỗng" — giữ chữ <multipart> của Logbook.
                return null;
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("fields", fields);
            body.put("files", files);
            return MAPPER.writeValueAsString(body);
        } catch (Exception e) {
            log.debug("Không dựng được body multipart để ghi log: {}", e.getMessage());
            return null;
        }
    }

    // region Internals

    /** Lần theo chuỗi wrapper của Logbook (BodyReplacement → Caching → RemoteRequest). */
    private static HttpServletRequest unwrap(HttpRequest request) {
        HttpRequest current = request;
        while (current != null) {
            if (current instanceof HttpServletRequest servlet) {
                return servlet;
            }
            if (!(current instanceof ForwardingHttpRequest forwarding)) {
                return null;
            }
            current = forwarding.delegate();
        }
        return null;
    }

    private static boolean isMultipart(String contentType) {
        return contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith(MULTIPART);
    }

    private static boolean isFile(Part part) {
        if (part.getSubmittedFileName() == null) {
            return false;
        }
        String type = part.getContentType();
        return type == null || TEXT_PART_TYPES.stream().noneMatch(t -> type.toLowerCase(Locale.ROOT).startsWith(t));
    }

    private static Map<String, Object> describeFile(Part part) {
        Map<String, Object> file = new LinkedHashMap<>();
        file.put("field", part.getName());
        file.put("fileName", part.getSubmittedFileName());
        file.put("size", part.getSize());
        file.put("contentType", part.getContentType());
        return file;
    }

    private static String readText(Part part, Charset charset) throws java.io.IOException {
        try (InputStream in = part.getInputStream()) {
            return new String(in.readAllBytes(), charset);
        }
    }

    /** Cùng tên xuất hiện nhiều lần (checkbox, danh sách) thì gom thành mảng. */
    @SuppressWarnings("unchecked")
    private static void addField(Map<String, Object> fields, String name, String value) {
        Object existing = fields.get(name);
        if (existing == null) {
            fields.put(name, value);
        } else if (existing instanceof List<?> list) {
            ((List<Object>) list).add(value);
        } else {
            List<Object> values = new ArrayList<>();
            values.add(existing);
            values.add(value);
            fields.put(name, values);
        }
    }

    /**
     * Che theo TÊN trường; giá trị là JSON (part {@code data} dạng Blob) thì che tiếp các khoá trùng
     * tên ở mọi tầng bên trong — giống {@code obfuscate.json-body-fields} làm với body JSON.
     */
    private String mask(String name, String value) {
        if (name != null && maskedNames.contains(name)) {
            return replacement;
        }
        if (value == null || maskedNames.isEmpty() || !looksLikeJson(value)) {
            return value;
        }
        try {
            JsonNode node = MAPPER.readTree(value);
            return maskJson(node) ? MAPPER.writeValueAsString(node) : value;
        } catch (Exception e) {
            return value;
        }
    }

    /** @return {@code true} nếu đã che ít nhất một khoá. */
    private boolean maskJson(JsonNode node) {
        boolean changed = false;
        if (node instanceof ObjectNode object) {
            List<String> names = new ArrayList<>();
            object.fieldNames().forEachRemaining(names::add);
            for (String key : names) {
                if (maskedNames.contains(key)) {
                    object.put(key, replacement);
                    changed = true;
                } else {
                    changed |= maskJson(object.get(key));
                }
            }
        } else if (node != null && node.isArray()) {
            for (JsonNode child : node) {
                changed |= maskJson(child);
            }
        }
        return changed;
    }

    private static boolean looksLikeJson(String value) {
        String v = value.stripLeading();
        return v.startsWith("{") || v.startsWith("[");
    }

    private static Charset resolveCharset(String encoding) {
        try {
            return encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
        } catch (Exception e) {
            return StandardCharsets.UTF_8;
        }
    }

    // endregion
}
