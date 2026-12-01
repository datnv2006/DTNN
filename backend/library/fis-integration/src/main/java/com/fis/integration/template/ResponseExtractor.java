package com.fis.integration.template;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Trích response bên thứ 3 → field của mình theo spec JSON {@code {"field":"$.json.path"}} (JsonPath).
 *
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ResponseExtractor {

    private static final Configuration JSONPATH_CONFIG = Configuration.defaultConfiguration()
            .addOptions(Option.SUPPRESS_EXCEPTIONS, Option.DEFAULT_PATH_LEAF_TO_NULL);

    private final ObjectMapper objectMapper;

    /**
     * @param responseBody response thô (JSON) của bên thứ 3
     * @param extractSpec  map JSON {field: jsonPath}; rỗng = trả toàn bộ response parse được
     * @return map field → giá trị đã trích
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> extract(String responseBody, String extractSpec) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (responseBody == null || responseBody.isBlank()) {
            return result;
        }

        // Không khai báo spec → cố parse toàn bộ response thành map; nếu không phải JSON → giữ raw.
        if (extractSpec == null || extractSpec.isBlank()) {
            try {
                return objectMapper.readValue(responseBody, Map.class);
            } catch (Exception ex) {
                result.put("raw", responseBody);
                return result;
            }
        }

        DocumentContext ctx = JsonPath.using(JSONPATH_CONFIG).parse(responseBody);
        Map<String, Object> spec;
        try {
            spec = objectMapper.readValue(extractSpec, Map.class);
        } catch (Exception ex) {
            log.error("responseExtract không parse được thành JSON: {}", ex.getMessage());
            result.put("raw", responseBody);
            return result;
        }

        spec.forEach((field, pathObj) -> {
            String path = String.valueOf(pathObj);
            try {
                result.put(field, ctx.read(path));
            } catch (Exception ex) {
                log.debug("Không trích được field '{}' theo path '{}': {}", field, path, ex.getMessage());
                result.put(field, null);
            }
        });
        return result;
    }
}
