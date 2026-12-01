package com.fis.configengine.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.core.helper.MessageHelper;
import com.fis.core.helper.RestClientHelper;
import com.fis.integration.auth.AuthApplier;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.model.EndpointConfig;
import com.fis.integration.model.mapper.EndpointMapper;
import com.fis.integration.repository.ItgEndpointRepository;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/**
 * Lấy danh sách lựa chọn cho ô chọn có nguồn {@code API}: {@code SOURCE_REF} là
 * {@code ITG_ENDPOINT.CODE} của điểm kết nối loại LOOKUP (tu-dien-truong.md §4.3, diem-ket-noi.md).
 *
 * <p>Khác {@code IntegrationService.execute}: đây là lệnh ĐỌC chạy mỗi lần mở form, nên không thử lại
 * nhiều lần và không đẩy dead-letter khi lỗi. Địa chỉ gọi chỉ lấy từ cấu hình trong DB, client không
 * gửi URL. Chỉ cho {@code GET}. Điểm kết nối nội bộ (INTERNAL_LOOKUP) được chuyển tiếp token đăng nhập
 * của người dùng nếu cấu hình không tự khai xác thực; điểm bên ngoài thì KHÔNG bao giờ nhận token đó.
 *
 * <p>Kết quả cache trong bộ nhớ theo {@code CACHE_TTL_SEC} của điểm kết nối (trống/0 = không cache).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocFieldApiOptionLoader {

    static final String TYPE_INTERNAL_LOOKUP = "INTERNAL_LOOKUP";
    static final String TYPE_EXTERNAL_LOOKUP = "EXTERNAL_LOOKUP";
    private static final int MAX_OPTIONS = 1000;
    private static final int MAX_CACHE_ENTRIES = 200;
    /** Tên khoá thường gặp bọc mảng kết quả: {@code {"data":[…]}}, {@code {"data":{"content":[…]}}}… */
    private static final List<String> WRAPPER_KEYS =
            List.of("data", "content", "items", "records", "list", "result", "results");

    private final ItgEndpointRepository endpointRepository;
    private final EndpointMapper endpointMapper;
    private final AuthApplier authApplier;
    private final RestClientHelper restClientHelper;
    private final ObjectMapper objectMapper;
    private final MessageHelper messageHelper;

    private final Map<String, CachedOptions> cache = new ConcurrentHashMap<>();

    private record CachedOptions(List<DocFieldOptionDto> options, long expiresAtMillis) {
    }

    public List<DocFieldOptionDto> load(String endpointCode, String fieldKey, Map<String, String> params) {
        if (!StringUtils.hasText(endpointCode)) {
            throw new ValidationException(messageHelper.getMessage("docFieldOption.api.invalid", fieldKey));
        }
        ItgEndpoint endpoint = endpointRepository.findByCodeAndActive(endpointCode.trim(), 1)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("docFieldOption.api.endpointNotFound", endpointCode, fieldKey)));

        if (!isLookupType(endpoint.getEndpointType())
                || !"GET".equalsIgnoreCase(endpoint.getHttpMethod())
                || !StringUtils.hasText(endpoint.getValueField())) {
            log.warn("Điểm kết nối {} không dùng được làm nguồn chọn (loại={}, method={}, valueField={})",
                    endpointCode, endpoint.getEndpointType(), endpoint.getHttpMethod(), endpoint.getValueField());
            throw new ValidationException(messageHelper.getMessage("docFieldOption.api.invalid", fieldKey));
        }

        Map<String, String> safeParams = params == null ? Map.of() : new TreeMap<>(params);
        String cacheKey = endpoint.getCode() + "|" + safeParams;
        int ttlSec = endpoint.getCacheTtlSec() == null ? 0 : endpoint.getCacheTtlSec();
        if (ttlSec > 0) {
            CachedOptions hit = cache.get(cacheKey);
            if (hit != null && hit.expiresAtMillis() > System.currentTimeMillis()) {
                return hit.options();
            }
        }

        List<DocFieldOptionDto> options;
        try {
            options = fetch(endpoint, safeParams);
        } catch (RuntimeException e) {
            // Không đẩy URL / nội dung lỗi của hệ bên kia ra client; log đủ để dò cấu hình
            log.warn("Gọi điểm kết nối {} (trường {}) lỗi: {}", endpointCode, fieldKey, e.getMessage());
            throw new ValidationException(messageHelper.getMessage("docFieldOption.api.failed", fieldKey, endpointCode));
        }

        if (ttlSec > 0) {
            if (cache.size() >= MAX_CACHE_ENTRIES) {
                cache.clear();
            }
            cache.put(cacheKey, new CachedOptions(options, System.currentTimeMillis() + ttlSec * 1000L));
        }
        return options;
    }

    private List<DocFieldOptionDto> fetch(ItgEndpoint endpoint, Map<String, String> params) {
        String body = fetchBody(endpoint, params, null);
        return extractOptions(objectMapper, body, endpoint.getValueField(), endpoint.getLabelField());
    }

    /**
     * GET điểm kết nối và trả body thô — dùng chung cho danh sách chọn và "Lấy dữ liệu ngoài"
     * ({@code DOC_TYPE_LOOKUP}). Cùng luật xác thực/chuyển tiếp token như {@link #load}; không cache,
     * không thử lại, không dead-letter. {@code pathRenderer} (nếu có) dựng lại {@code PATH} trước khi gọi.
     */
    String fetchBody(ItgEndpoint endpoint, Map<String, String> params, UnaryOperator<String> pathRenderer) {
        EndpointConfig cfg = endpointMapper.toConfig(endpoint);
        if (pathRenderer != null) {
            cfg.setPath(pathRenderer.apply(cfg.getPath()));
        }
        HttpHeaders headers = authApplier.apply(null, null, cfg);
        forwardUserToken(endpoint, cfg, headers);

        return restClientHelper.exchange(
                HttpMethod.GET, buildUrl(cfg), headers, null, params.isEmpty() ? null : params, null, String.class);
    }

    /** Điểm NỘI BỘ không khai xác thực ⇒ chuyển tiếp Bearer của người dùng (nếu có). Điểm ngoài: không. */
    private void forwardUserToken(ItgEndpoint endpoint, EndpointConfig cfg, HttpHeaders headers) {
        boolean noOwnAuth = !StringUtils.hasText(cfg.getAuthType()) || "NONE".equalsIgnoreCase(cfg.getAuthType());
        if (!TYPE_INTERNAL_LOOKUP.equalsIgnoreCase(endpoint.getEndpointType()) || !noOwnAuth
                || headers.containsKey(HttpHeaders.AUTHORIZATION)) {
            return;
        }
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes servletAttrs) {
            String auth = servletAttrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
            if (StringUtils.hasText(auth)) {
                headers.set(HttpHeaders.AUTHORIZATION, auth);
            }
        }
    }

    static boolean isLookupType(String type) {
        return TYPE_INTERNAL_LOOKUP.equalsIgnoreCase(type) || TYPE_EXTERNAL_LOOKUP.equalsIgnoreCase(type);
    }

    private static String buildUrl(EndpointConfig cfg) {
        String base = cfg.getBaseUrl() == null ? "" : cfg.getBaseUrl().trim();
        String path = cfg.getPath() == null ? "" : cfg.getPath().trim();
        if (path.isEmpty()) {
            return base;
        }
        if (base.endsWith("/") && path.startsWith("/")) {
            return base + path.substring(1);
        }
        if (!base.endsWith("/") && !path.startsWith("/")) {
            return base + "/" + path;
        }
        return base + path;
    }

    /**
     * Trích {@code {value,label}} từ JSON trả về. Chấp nhận mảng ở gốc hoặc bọc trong
     * {@code data/content/items/records/list/result(s)} (lồng tối đa 3 tầng). Tên trường nhận cả dạng
     * lồng {@code a.b}. Bỏ phần tử thiếu giá trị; thiếu nhãn thì lấy giá trị làm nhãn.
     */
    static List<DocFieldOptionDto> extractOptions(ObjectMapper mapper, String json, String valueField,
                                                   String labelField) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        JsonNode root;
        try {
            root = mapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException("Response không phải JSON", e);
        }
        JsonNode array = findArray(root, 0);
        if (array == null) {
            return List.of();
        }
        List<DocFieldOptionDto> options = new ArrayList<>();
        Set<String> seen = new java.util.HashSet<>();
        for (JsonNode item : array) {
            if (options.size() >= MAX_OPTIONS) {
                break;
            }
            toOption(item, valueField, labelField, seen).ifPresent(options::add);
        }
        return options;
    }

    /** Một phần tử → tuỳ chọn; rỗng khi thiếu giá trị hoặc giá trị đã có ({@code seen}). */
    private static java.util.Optional<DocFieldOptionDto> toOption(JsonNode item, String valueField, String labelField,
                                                                  Set<String> seen) {
        String value = text(field(item, valueField));
        if (value == null || value.isBlank() || !seen.add(value)) {
            return java.util.Optional.empty();
        }
        String label = StringUtils.hasText(labelField) ? text(field(item, labelField)) : null;
        return java.util.Optional.of(DocFieldOptionDto.builder()
                .value(value)
                .label(label == null || label.isBlank() ? value : label)
                .build());
    }

    private static JsonNode findArray(JsonNode node, int depth) {
        if (node == null || depth > 3) {
            return null;
        }
        if (node.isArray()) {
            return node;
        }
        if (node.isObject()) {
            for (String key : WRAPPER_KEYS) {
                JsonNode found = findArray(node.get(key), depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JsonNode field(JsonNode item, String name) {
        if (item == null || !StringUtils.hasText(name)) {
            return null;
        }
        String n = name.trim();
        return n.indexOf('.') >= 0 ? item.at("/" + n.replace('.', '/')) : item.get(n);
    }

    private static String text(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        return node.isValueNode() ? node.asText() : node.toString();
    }
}
