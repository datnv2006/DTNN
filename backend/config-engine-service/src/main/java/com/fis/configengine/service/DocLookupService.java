package com.fis.configengine.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DocLookupResultDto;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeLookup;
import com.fis.configengine.entity.DocTypeLookupMap;
import com.fis.configengine.model.request.DocLookupRequest;
import com.fis.configengine.repository.DocTypeLookupMapRepository;
import com.fis.configengine.repository.DocTypeLookupRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.repository.ItgEndpointRepository;
import com.fis.integration.template.ResponseExtractor;
import com.fis.integration.template.TemplateService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * "Lấy dữ liệu ngoài" của chứng từ động ({@code DOC_TYPE_LOOKUP} + {@code DOC_TYPE_LOOKUP_MAP}):
 * người dùng nhập/đổi {@code TRIGGER_FIELD} ⇒ gọi điểm kết nối ({@code ITG_ENDPOINT}, loại
 * INTERNAL_LOOKUP/EXTERNAL_LOOKUP) ⇒ trích từng {@code JSON_PATH} ⇒ trả {@code FIELD_KEY → giá trị}
 * cho FE điền vào form.
 *
 * <p>Client chỉ gửi mã chứng từ + tên trường + giá trị; địa chỉ gọi lấy hoàn toàn từ cấu hình DB.
 * Giá trị nội suy vào {@code PATH} được URL-encode để không đổi được đoạn đường dẫn tới host đã cấu hình.
 * Lệnh ĐỌC theo thao tác người dùng: không cache, không thử lại, không dead-letter.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocLookupService {

    static final String TRANSFORM_UPPER = "UPPER";
    static final String TRANSFORM_DATE_VI = "DATE_VI";
    static final String TRANSFORM_NUMBER = "NUMBER";

    private static final Pattern ISO_DATE_PREFIX = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}.*");
    private static final DateTimeFormatter DATE_VI = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final DocTypeRepository docTypeRepository;
    private final DocTypeLookupRepository lookupRepository;
    private final DocTypeLookupMapRepository lookupMapRepository;
    private final ItgEndpointRepository endpointRepository;
    private final DocFieldApiOptionLoader apiLoader;
    private final TemplateService templateService;
    private final ResponseExtractor responseExtractor;
    private final ObjectMapper objectMapper;
    private final MessageHelper messageHelper;

    public DocLookupResultDto execute(DocLookupRequest request) {
        if (request == null || !StringUtils.hasText(request.getCode())
                || !StringUtils.hasText(request.getTriggerField())) {
            throw new ValidationException(messageHelper.getMessage("docLookup.validation.required"));
        }
        if (!StringUtils.hasText(request.getValue())) {
            throw new ValidationException(messageHelper.getMessage("docLookup.validation.value.required"));
        }
        String triggerField = request.getTriggerField().trim();
        String value = request.getValue().trim();

        DocType docType = docTypeRepository.findByCodeIgnoreCase(request.getCode().trim())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("businessMinutes.docType.notFound", request.getCode())));

        DocTypeLookup lookup = lookupRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                .filter(l -> isActive(l.getStatus()) && triggerField.equalsIgnoreCase(l.getTriggerField()))
                .findFirst()
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("docLookup.notConfigured", triggerField, docType.getCode())));

        List<DocTypeLookupMap> maps = activeMaps(lookup);
        ItgEndpoint endpoint = resolveEndpoint(lookup, triggerField);

        String body = call(endpoint, lookup, triggerField, value, request.getValues());
        Map<String, Object> values = extractValues(body, maps, lookup.getEndpointCode());

        return DocLookupResultDto.builder()
                .triggerField(lookup.getTriggerField())
                .fillMode(lookup.getFillMode())
                .values(values)
                .build();
    }

    private List<DocTypeLookupMap> activeMaps(DocTypeLookup lookup) {
        return lookupMapRepository.findByDocTypeLookupIdIn(List.of(lookup.getDocTypeLookupId())).stream()
                .filter(m -> isActive(m.getStatus()) && !DocTypeLookupMap.APPLY_WHEN_KEY.equals(m.getFieldKey()))
                .sorted(Comparator.comparing(m -> m.getSortOrder() != null ? m.getSortOrder() : 0))
                .toList();
    }

    private ItgEndpoint resolveEndpoint(DocTypeLookup lookup, String triggerField) {
        ItgEndpoint endpoint = endpointRepository.findByCodeAndActive(lookup.getEndpointCode().trim(), 1)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(
                        "docLookup.endpointNotFound", lookup.getEndpointCode(), triggerField)));
        if (!DocFieldApiOptionLoader.isLookupType(endpoint.getEndpointType())
                || !"GET".equalsIgnoreCase(endpoint.getHttpMethod())) {
            log.warn("Điểm kết nối {} không dùng được để lấy dữ liệu ngoài (loại={}, method={})",
                    lookup.getEndpointCode(), endpoint.getEndpointType(), endpoint.getHttpMethod());
            throw new ValidationException(messageHelper.getMessage("docLookup.endpointInvalid", lookup.getEndpointCode()));
        }
        return endpoint;
    }

    /**
     * PATH có {@code ${...}} ⇒ dựng từ {@code input} (gồm {@code value}, trường kích hoạt và các ô khác của form);
     * không có ⇒ gửi giá trị kích hoạt dạng query string {@code ?<TRIGGER_FIELD>=giá trị}.
     */
    private String call(ItgEndpoint endpoint, DocTypeLookup lookup, String triggerField, String value,
                        Map<String, String> formValues) {
        boolean templated = endpoint.getPath() != null && endpoint.getPath().contains("${");
        Map<String, String> queryParams = templated ? Map.of() : Map.of(triggerField, value);
        try {
            return apiLoader.fetchBody(endpoint, queryParams, templated
                    ? path -> templateService.renderStrict(path, Map.of("input", encodedInput(formValues, triggerField, value)))
                    : null);
        } catch (RuntimeException e) {
            // Không đẩy URL / nội dung lỗi của hệ bên kia ra client; log đủ để dò cấu hình
            log.warn("Lấy dữ liệu ngoài qua điểm kết nối {} (trường {}) lỗi: {}",
                    lookup.getEndpointCode(), triggerField, e.getMessage());
            throw new ValidationException(messageHelper.getMessage(
                    "docLookup.failed", triggerField, lookup.getEndpointCode()));
        }
    }

    private Map<String, Object> extractValues(String body, List<DocTypeLookupMap> maps, String endpointCode) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (maps.isEmpty() || !StringUtils.hasText(body)) {
            return result;
        }
        Map<String, String> spec = new LinkedHashMap<>();
        maps.forEach(m -> spec.put(m.getFieldKey(), m.getJsonPath()));

        Map<String, Object> extracted;
        try {
            extracted = responseExtractor.extract(body, objectMapper.writeValueAsString(spec));
        } catch (JsonProcessingException | RuntimeException e) {
            log.warn("Không đọc được kết quả của điểm kết nối {}: {}", endpointCode, e.getMessage());
            throw new ValidationException(messageHelper.getMessage("docLookup.badResponse", endpointCode));
        }
        for (DocTypeLookupMap m : maps) {
            Object v = extracted.get(m.getFieldKey());
            if (v != null) {
                result.put(m.getFieldKey(), applyTransform(m.getTransform(), v));
            }
        }
        return result;
    }

    /** Ô khác trên form + giá trị kích hoạt, đã URL-encode để nội suy an toàn vào đường dẫn. */
    private static Map<String, String> encodedInput(Map<String, String> formValues, String triggerField, String value) {
        Map<String, String> input = new HashMap<>();
        if (formValues != null) {
            formValues.forEach((k, v) -> {
                if (k != null && v != null) {
                    input.put(k, encode(v));
                }
            });
        }
        input.put(triggerField, encode(value));
        input.put("value", encode(value));
        return input;
    }

    private static String encode(String raw) {
        return URLEncoder.encode(raw, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /**
     * Đổi dạng giá trị trước khi điền (DOC_TYPE_LOOKUP_MAP.TRANSFORM). Giá trị không phải số/chuỗi
     * (object, mảng) được ghi ra JSON. TRANSFORM lạ hoặc giá trị không đổi được thì giữ nguyên.
     */
    Object applyTransform(String transform, Object raw) {
        Object value = raw;
        if (raw instanceof Map || raw instanceof List) {
            try {
                value = objectMapper.writeValueAsString(raw);
            } catch (JsonProcessingException e) {
                value = String.valueOf(raw);
            }
        }
        if (!StringUtils.hasText(transform)) {
            return value;
        }
        String text = String.valueOf(value);
        switch (transform.trim().toUpperCase(Locale.ROOT)) {
            case TRANSFORM_UPPER:
                return text.toUpperCase(Locale.ROOT);
            case TRANSFORM_DATE_VI:
                return toDateVi(text);
            case TRANSFORM_NUMBER:
                return toPlainNumber(text);
            default:
                log.warn("TRANSFORM {} chưa được hỗ trợ khi lấy dữ liệu ngoài — giữ nguyên giá trị", transform);
                return value;
        }
    }

    private static String toDateVi(String text) {
        String trimmed = text.trim();
        if (!ISO_DATE_PREFIX.matcher(trimmed).matches()) {
            return text;
        }
        try {
            return LocalDate.parse(trimmed.substring(0, 10)).format(DATE_VI);
        } catch (RuntimeException e) {
            return text;
        }
    }

    private static String toPlainNumber(String text) {
        try {
            return new BigDecimal(text.trim()).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            return text;
        }
    }

    private static boolean isActive(Integer status) {
        return status == null || status == 1;
    }
}
