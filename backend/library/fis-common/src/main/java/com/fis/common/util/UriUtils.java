package com.fis.common.util;

import com.fis.common.constants.CommonConstants;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.lang.Nullable;
import org.springframework.util.CollectionUtils;
import org.springframework.web.util.UriComponentsBuilder;

import java.lang.reflect.Array;
import java.net.URI;
import java.util.Locale;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class UriUtils {
    
    /**
     * Build a URI from template + path variables + query parameters.
     * Supports scalar, Iterable, and Object[] for query param values.
     */
    public static URI buildUri(String url, @Nullable Map<String, ?> pathVars, @Nullable Map<String, ?> queryParams) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(url);
        
        if (!CollectionUtils.isEmpty(queryParams)) {
            applyQueryParams(builder, queryParams);
        }
        
        return (pathVars == null || pathVars.isEmpty())
                ? builder.build().encode().toUri()
                : builder.buildAndExpand(pathVars).encode().toUri();
    }
    
    /**
     * Normalizes a base URL to ensure it does not end with a trailing slash.
     *
     * @param baseUrl The base URL to normalize.
     * @return The normalized base URL without a trailing slash.
     */
    public static String normalizeBaseUrl(String baseUrl) {
        if (ValidationUtils.isNullOrEmpty(baseUrl)) {
            return baseUrl;
        }
        return baseUrl.endsWith(CommonConstants.SLASH) ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }
    
    /**
     * Normalize a path for safe concatenation with base URL.
     * - Return empty string if input is null or blank
     * - Lowercase all characters
     * - Collapse multiple slashes to one
     * - Remove trailing slash (except root "/")
     */
    public static String normalizePath(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String s = raw.toLowerCase(Locale.ROOT).replaceAll("//+", CommonConstants.SLASH);
        if (s.length() > 1 && s.endsWith(CommonConstants.SLASH)) {
            return s.substring(0, s.length() - 1);
        }
        return s;
    }
    
    // region Internals
    
    /**
     * Apply all query params with null-safe handling.
     */
    private static void applyQueryParams(UriComponentsBuilder builder, Map<String, ?> queryParams) {
        for (Map.Entry<String, ?> e : queryParams.entrySet()) {
            addQueryParam(builder, e.getKey(), e.getValue());
        }
    }
    
    /**
     * Add one query param: supports scalar, Iterable and array (even primitive).
     */
    private static void addQueryParam(UriComponentsBuilder builder, String key, @Nullable Object val) {
        if (val == null) {
            return;
        }
        if (val instanceof Iterable<?>) {
            for (Object v : (Iterable<?>) val) {
                builder.queryParam(key, v);
            }
            return;
        }
        if (val.getClass().isArray()) {
            builder.queryParam(key, toObjectArray(val));
            return;
        }
        builder.queryParam(key, val);
    }
    
    /**
     * Convert any array (Object[] or primitive[]) to Object[].
     */
    private static Object[] toObjectArray(Object array) {
        int len = Array.getLength(array);
        Object[] out = new Object[len];
        for (int i = 0; i < len; i++) {
            out[i] = Array.get(array, i);
        }
        return out;
    }
    
    // endregion
}
