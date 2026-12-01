package com.fis.core.util;

import com.fis.common.util.ObjectUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.lang.Nullable;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HttpUtils {
    
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();
    
    // region Request Body & Content-Type
    
    /**
     * Checks if the given HTTP method supports having a body.
     *
     * @param method the HTTP method to check
     * @return true if the method supports a body, false otherwise
     */
    public static boolean isBodySupported(HttpMethod method) {
        if (method == null) {
            return false; // If the method is null, assume it cannot have a body
        }
        
        // Only certain HTTP methods support a body
        return method == HttpMethod.POST
                || method == HttpMethod.PUT
                || method == HttpMethod.PATCH
                || method == HttpMethod.DELETE;
    }
    
    /**
     * Checks if the given headers indicate a multipart request.
     *
     * @param headers the HTTP headers to check
     * @return true if the request is multipart, false otherwise
     */
    public static boolean isMultipart(HttpHeaders headers) {
        if (headers == null) {
            return false; // If headers are null, assume it's not multipart
        }
        
        MediaType contentType = headers.getContentType();
        
        // Check if the content type is multipart
        return contentType != null && MediaType.MULTIPART_FORM_DATA.includes(contentType);
    }
    
    /**
     * Determines whether the request body should be logged.
     *
     * @param method  the HTTP method of the request
     * @param headers the HTTP headers of the request
     * @return true if the body should be logged, false otherwise
     */
    public static boolean shouldLogRequestBody(HttpMethod method, HttpHeaders headers) {
        // Only log body if the HTTP method supports a body and the request is not multipart
        return isBodySupported(method) && !isMultipart(headers);
    }
    
    // endregion
    
    // region Response Handling
    
    /**
     * Checks if the response contains binary data or media files like images, videos, or documents.
     *
     * @param httpHeaders the HTTP headers to inspect
     * @return true if the response contains binary data or media files, false otherwise
     */
    public static boolean isBinaryOrMediaResponse(HttpHeaders httpHeaders) {
        if (httpHeaders == null || !httpHeaders.containsKey(HttpHeaders.CONTENT_TYPE)) {
            return false;
        }
        
        String contentType = httpHeaders.getFirst(HttpHeaders.CONTENT_TYPE);
        if (contentType == null) {
            return false;
        }
        
        contentType = contentType.toLowerCase();
        return contentType.startsWith(MediaType.APPLICATION_OCTET_STREAM_VALUE) // Check for binary file type (general binary stream)
                || contentType.startsWith("image/") // Check for image files (e.g., JPEG, PNG, GIF)
                || contentType.startsWith("video/") // Check for video files (e.g., MP4, AVI, MPEG)
                || contentType.startsWith(MediaType.APPLICATION_PDF_VALUE)
                || contentType.startsWith("application/vnd.") // Check for Microsoft Office files (e.g., Word, Excel, PowerPoint)
                || contentType.startsWith("application/msword") // Check for older Microsoft Word files
                || contentType.startsWith("application/x-"); // Check for custom binary types (e.g., archives, executables)
    }
    
    // endregion
    
    // region Path Matching
    
    /**
     * Checks if the given path matches any of the exclude patterns.
     *
     * @param path        the current request path
     * @param excludeUrls the list of URL patterns to exclude
     * @return true if the path matches an exclude pattern, false otherwise
     */
    public static boolean isPathExcluded(String path, List<String> excludeUrls) {
        if (excludeUrls == null || excludeUrls.isEmpty()) {
            return false;
        }
        
        return excludeUrls.stream().anyMatch(pattern -> PATH_MATCHER.match(pattern, path));
    }
    
    // endregion
    
    // region Header Utilities
    
    /**
     * Return a header instance where Content-Type/Accept are filled ONLY IF missing.
     * Pass null to leave a part unchanged.
     */
    public static HttpHeaders withNegotiation(@Nullable HttpHeaders headers,
                                              @Nullable MediaType contentType,
                                              @Nullable List<MediaType> accept) {
        HttpHeaders h = (headers == null ? new HttpHeaders() : headers);
        if (contentType != null && !h.containsKey(HttpHeaders.CONTENT_TYPE)) {
            h.setContentType(contentType);
        }
        if (accept != null && !accept.isEmpty() && !h.containsKey(HttpHeaders.ACCEPT)) {
            h.setAccept(accept);
        }
        return h;
    }
    
    /**
     * Set Content-Type if missing.
     */
    public static HttpHeaders contentTypeIfMissing(@Nullable HttpHeaders headers, MediaType contentType) {
        HttpHeaders h = (headers == null ? new HttpHeaders() : headers);
        if (!h.containsKey(HttpHeaders.CONTENT_TYPE)) {
            h.setContentType(contentType);
        }
        return h;
    }
    
    /**
     * Set Accept if missing.
     */
    public static HttpHeaders acceptIfMissing(@Nullable HttpHeaders headers, MediaType... accept) {
        HttpHeaders h = (headers == null ? new HttpHeaders() : headers);
        if (accept != null && accept.length > 0 && !h.containsKey(HttpHeaders.ACCEPT)) {
            h.setAccept(List.of(accept));
        }
        return h;
    }
    
    /**
     * JSON: Content-Type & Accept application/json (only if missing).
     */
    public static HttpHeaders withJson(@Nullable HttpHeaders headers) {
        return withNegotiation(headers, MediaType.APPLICATION_JSON, List.of(MediaType.APPLICATION_JSON));
    }
    
    /**
     * XML: Content-Type & Accept application/xml (only if missing).
     */
    public static HttpHeaders withXml(@Nullable HttpHeaders headers) {
        MediaType xml = MediaType.APPLICATION_XML;
        return withNegotiation(headers, xml, List.of(xml));
    }
    
    /**
     * SOAP 1.1: Content-Type text/xml (Accept xml).
     */
    public static HttpHeaders withSoap11(@Nullable HttpHeaders headers) {
        return withNegotiation(headers, MediaType.TEXT_XML, List.of(MediaType.APPLICATION_XML, MediaType.TEXT_XML));
    }
    
    /**
     * SOAP 1.2: Content-Type application/soap+xml (Accept xml).
     */
    public static HttpHeaders withSoap12(@Nullable HttpHeaders headers) {
        MediaType soap12 = MediaType.parseMediaType("application/soap+xml");
        return withNegotiation(headers, soap12, List.of(MediaType.APPLICATION_XML, soap12));
    }
    
    // endregion
    
    // region Servlet Request
    
    /**
     * Return the {@link HttpServletRequest} currently bound to this thread,
     * or {@code null} if none (e.g., outside web request, or not bound).
     *
     * @return current request or {@code null}
     */
    public static HttpServletRequest currentRequest() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs != null ? attrs.getRequest() : null;
    }
    
    /**
     * Get an attribute as raw {@link Object}.
     *
     * @param request the HTTP request (nullable)
     * @param name    attribute name (nullable)
     * @return the attribute object, or {@code null} if request/name is null or attribute missing
     */
    public static Object getAttribute(HttpServletRequest request, String name) {
        if (request == null || name == null) {
            return null;
        }
        return request.getAttribute(name);
    }
    
    /**
     * Get a typed attribute if present and assignable to the expected type.
     *
     * @param request the HTTP request (nullable)
     * @param name    attribute name (nullable)
     * @param type    expected class type (nullable)
     * @param <T>     attribute type
     * @return typed value, or {@code null} if missing/mismatched/request or name/type is null
     */
    public static <T> T getAttribute(HttpServletRequest request, String name, Class<T> type) {
        if (request == null || name == null || type == null) {
            return null;
        }
        Object value = request.getAttribute(name);
        return ObjectUtils.safeCast(value, type);
    }
    
    /**
     * Get a typed attribute, or a default value when absent or wrong type.
     *
     * @param request      the HTTP request (nullable)
     * @param name         attribute name (nullable)
     * @param type         expected class type (nullable)
     * @param defaultValue value to return when attribute is missing or mismatched
     * @param <T>          attribute type
     * @return attribute value or {@code defaultValue}
     */
    public static <T> T getAttributeOrDefault(HttpServletRequest request,
                                              String name,
                                              Class<T> type,
                                              T defaultValue) {
        T value = getAttribute(request, name, type);
        return value != null ? value : defaultValue;
    }
    
    /**
     * Get a String attribute if present and of type String.
     *
     * @param request the HTTP request (nullable)
     * @param name    attribute name (nullable)
     * @return String value or {@code null} if missing/mismatched/request or name is null
     */
    public static String getAttributeAsString(HttpServletRequest request, String name) {
        return getAttribute(request, name, String.class);
    }
    
    /**
     * Set or remove an attribute on the given request.
     *
     * <p>If {@code value} is {@code null}, the attribute is removed.</p>
     *
     * @param request the HTTP request (nullable)
     * @param name    attribute name (nullable)
     * @param value   attribute value; {@code null} to remove
     */
    public static void setAttribute(HttpServletRequest request, String name, Object value) {
        if (request == null || name == null) {
            return;
        }
        if (value == null) {
            request.removeAttribute(name);
        } else {
            request.setAttribute(name, value);
        }
    }
    
    /**
     * Remove an attribute on the given request (no-op if request/name is null).
     *
     * @param request the HTTP request (nullable)
     * @param name    attribute name (nullable)
     */
    public static void removeAttribute(HttpServletRequest request, String name) {
        if (request == null || name == null) {
            return;
        }
        request.removeAttribute(name);
    }
    
    /**
     * Get an attribute as raw {@link Object} from the current request.
     *
     * @param name attribute name (nullable)
     * @return attribute object or {@code null} if no request bound/name null/missing
     */
    public static Object getAttribute(String name) {
        return getAttribute(currentRequest(), name);
    }
    
    /**
     * Get a typed attribute from the current request.
     *
     * @param name attribute name (nullable)
     * @param type expected class type (nullable)
     * @param <T>  attribute type
     * @return typed value or {@code null} if missing/mismatched/no request/name/type null
     */
    public static <T> T getAttribute(String name, Class<T> type) {
        return getAttribute(currentRequest(), name, type);
    }
    
    /**
     * Get a typed attribute with default from the current request.
     *
     * @param name         attribute name (nullable)
     * @param type         expected class type (nullable)
     * @param defaultValue value to return when attribute is missing or mismatched
     * @param <T>          attribute type
     * @return attribute value or {@code defaultValue}
     */
    public static <T> T getAttributeOrDefault(String name, Class<T> type, T defaultValue) {
        return getAttributeOrDefault(currentRequest(), name, type, defaultValue);
    }
    
    /**
     * Get a String attribute from the current request.
     *
     * @param name attribute name (nullable)
     * @return String value or {@code null} if missing/mismatched/no request
     */
    public static String getAttributeAsString(String name) {
        return getAttributeAsString(currentRequest(), name);
    }
    
    /**
     * Set or remove (if value is null) an attribute on the current request (no-op if no request).
     *
     * @param name  attribute name (nullable)
     * @param value attribute value; {@code null} to remove
     */
    public static void setAttribute(String name, Object value) {
        setAttribute(currentRequest(), name, value);
    }
    
    /**
     * Remove an attribute on the current request (no-op if no request or name null).
     *
     * @param name attribute name (nullable)
     */
    public static void removeAttribute(String name) {
        removeAttribute(currentRequest(), name);
    }
    
    // endregion
    
    // region Request Parameters
    
    /**
     * Extract all request parameters as an immutable map where each key maps
     * to an immutable list of values. Preserves the order of parameters as provided
     * by the underlying request.
     *
     * @param request the HTTP request (nullable)
     * @return immutable map of parameters (empty if request is null)
     */
    public static Map<String, List<String>> getParameterListMap(HttpServletRequest request) {
        if (request == null) {
            return Map.of();
        }
        Map<String, String[]> raw = request.getParameterMap();
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Map.Entry<String, String[]> entry : raw.entrySet()) {
            String[] values = entry.getValue();
            List<String> list = (values != null ? List.of(values) : List.of());
            result.put(entry.getKey(), list);
        }
        return Collections.unmodifiableMap(result);
    }
    
    /**
     * Extract all request parameters from the current request as a map of lists.
     *
     * @return map of parameters (empty if no request bound)
     */
    public static Map<String, List<String>> getParameterListMap() {
        return getParameterListMap(currentRequest());
    }
    
    /**
     * Extract all request parameters as an immutable ordered map of first values.
     *
     * @param request the HTTP request (nullable)
     * @return immutable map of parameters (empty if request is null)
     */
    public static Map<String, String> getFirstParameterMap(HttpServletRequest request) {
        Map<String, List<String>> listMap = getParameterListMap(request);
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : listMap.entrySet()) {
            List<String> values = entry.getValue();
            result.put(entry.getKey(), (values != null && !values.isEmpty()) ? values.get(0) : null);
        }
        return Collections.unmodifiableMap(result);
    }
    
    /**
     * Extract all request parameters from the current request as an immutable ordered map of first values.
     *
     * @return immutable map of parameters (empty if no request bound)
     */
    public static Map<String, String> getFirstParameterMap() {
        return getFirstParameterMap(currentRequest());
    }
    
    // endregion
}
