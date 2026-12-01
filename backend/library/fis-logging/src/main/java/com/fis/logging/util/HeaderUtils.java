package com.fis.logging.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.zalando.logbook.HttpMessage;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 05/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HeaderUtils {
    
    /**
     * Convert headers from Logbook HttpMessage into a flat map.
     *
     * @param message the HttpMessage (request or response)
     * @return a map with first header value per key
     */
    public static Map<String, String> toSingleValueMap(HttpMessage message) {
        if (message == null || message.getHeaders() == null) {
            return Collections.emptyMap();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : message.getHeaders().entrySet()) {
            List<String> values = entry.getValue();
            if (values != null && !values.isEmpty()) {
                result.put(entry.getKey(), values.get(0));
            }
        }
        return result;
    }
    
    /**
     * Convert headers with joining multiple values into comma-separated string.
     *
     * @param message the HttpMessage (request or response)
     * @return a map with joined values per key
     */
    public static Map<String, String> toJoinedValueMap(HttpMessage message) {
        if (message == null || message.getHeaders() == null) {
            return Collections.emptyMap();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : message.getHeaders().entrySet()) {
            List<String> values = entry.getValue();
            if (values != null && !values.isEmpty()) {
                result.put(entry.getKey(), String.join(",", values));
            }
        }
        return result;
    }
}
