package com.fis.bpm.client.util;

import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.NotFoundException;
import com.fis.core.exception.UnauthorizedException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.Charset;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Utilities for mapping Spring {@link RestClientResponseException} to domain-specific exceptions.
 *
 * @author Phuc Vu Minh
 * @since 26/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RestClientExceptionUtils {
    
    /**
     * Max characters from response body to include in error messages (safety cap).
     */
    private static final int MAX_BODY_SNIPPET = 2_048;
    
    /**
     * Registry of built-in mappers (ordered).<br>
     * Key = HTTP status code.<br>
     * Value = function to map exception into domain exception.
     */
    private static final Map<Integer, BiFunction<RestClientResponseException, String, RuntimeException>> BUILTIN_MAPPERS = new LinkedHashMap<>();
    
    static {
        BUILTIN_MAPPERS.put(400, (ex, hint) -> new BadRequestException(buildMessage(hint, ex), ex));
        BUILTIN_MAPPERS.put(401, (ex, hint) -> new UnauthorizedException(buildMessage(hint, ex), ex));
        BUILTIN_MAPPERS.put(404, (ex, hint) -> new NotFoundException(buildMessage(hint, ex), ex));
    }
    
    /**
     * Attempts to map the given {@link RestClientResponseException} to a domain-specific exception
     * by iterating through the registered mappers.
     */
    @NonNull
    public static RuntimeException mapByRegistry(@NonNull RestClientResponseException ex) {
        return mapByRegistry(ex, null);
    }
    
    /**
     * Attempts to map the given {@link RestClientResponseException} to a domain-specific exception
     * by iterating through the registered mappers.
     */
    @NonNull
    public static RuntimeException mapByRegistry(@NonNull RestClientResponseException ex,
                                                 String messageHint) {
        int status = ex.getStatusCode().value();
        BiFunction<RestClientResponseException, String, RuntimeException> mapper = BUILTIN_MAPPERS.get(status);
        if (mapper != null) {
            return mapper.apply(ex, messageHint);
        }
        return ex;
    }
    
    /**
     * Registers a custom mapper for a specific HTTP status code.
     */
    public static void register(int status,
                                BiFunction<RestClientResponseException, String, RuntimeException> mapper) {
        BUILTIN_MAPPERS.put(status, mapper);
    }
    
    /**
     * Convenience: Map and rethrow (400 -> {@link BadRequestException}).
     */
    public static void rethrow400(@NonNull RestClientResponseException ex,
                                  @NonNull String badRequestMessage) {
        throw map400OrRethrow(ex, badRequestMessage);
    }
    
    /**
     * Map 400 Bad Request to {@link BadRequestException}, otherwise return the original exception.
     *
     * @param ex                the original exception
     * @param badRequestMessage message used when 400 occurs
     * @return mapped exception
     */
    @NonNull
    public static RuntimeException map400OrRethrow(@NonNull RestClientResponseException ex,
                                                   @NonNull String badRequestMessage) {
        if (ex.getStatusCode().value() == 400) {
            String detail = buildMessage(badRequestMessage, ex);
            return new BadRequestException(detail, ex);
        }
        return ex;
    }
    
    /**
     * Convenience: Map and rethrow.
     * <p>404 -> {@link NotFoundException} with the given message; others -> rethrow original.</p>
     *
     * @param ex              the original RestClient exception
     * @param notFoundMessage message used when 404 occurs (e.g., "Deployment not found: {id}")
     */
    public static void rethrow404(@NonNull RestClientResponseException ex,
                                  @NonNull String notFoundMessage) {
        throw map404OrRethrow(ex, notFoundMessage);
    }
    
    /**
     * Map 404 to {@link NotFoundException}, otherwise return the original exception.
     *
     * @param ex              the original exception
     * @param notFoundMessage message used when 404 occurs
     * @return a mapped exception to be thrown by caller
     */
    @NonNull
    public static RuntimeException map404OrRethrow(@NonNull RestClientResponseException ex,
                                                   @NonNull String notFoundMessage) {
        if (ex.getStatusCode().value() == 404) {
            String detail = buildMessage(notFoundMessage, ex);
            return new NotFoundException(detail, ex);
        }
        return ex;
    }
    
    /**
     * Generic mapper with override table and default factory.
     * <p>
     * Resolution order:
     * <ol>
     *   <li>If {@code overrides} contains a factory for {@code ex.getRawStatusCode()}, use it.</li>
     *   <li>Else apply built-in defaults (404 -> {@link NotFoundException}).</li>
     *   <li>Else if {@code defaultFactory} is provided, use it.</li>
     *   <li>Else return the original exception.</li>
     * </ol>
     *
     * @param ex             the original RestClient exception
     * @param overrides      optional map: HTTP status -> factory to create a RuntimeException
     * @param defaultFactory optional fallback factory for unmapped statuses
     * @return the mapped exception (ready to throw)
     */
    @NonNull
    public static RuntimeException map(@NonNull RestClientResponseException ex,
                                       @Nullable Map<Integer, Function<RestClientResponseException, RuntimeException>> overrides,
                                       @Nullable Function<RestClientResponseException, RuntimeException> defaultFactory) {
        int status = ex.getStatusCode().value();
        
        // Custom overrides by status code
        Function<RestClientResponseException, RuntimeException> factory = (overrides != null) ? overrides.get(status) : null;
        if (factory != null) {
            return factory.apply(ex);
        }
        
        // Built-in minimal mapping (safe default)
        if (status == 404) {
            return new NotFoundException(buildMessage("Resource not found", ex), ex);
        }
        
        // Optional default mapping
        if (defaultFactory != null) {
            return defaultFactory.apply(ex);
        }
        
        // Fallback: keep original
        return ex;
    }
    
    /**
     * Convenience overload with only overrides (no default factory).
     */
    @NonNull
    public static RuntimeException map(@NonNull RestClientResponseException ex,
                                       @Nullable Map<Integer, Function<RestClientResponseException, RuntimeException>> overrides) {
        return map(ex, overrides, null);
    }
    
    /**
     * Convenience overload with no overrides (apply built-in mapping only).
     */
    @NonNull
    public static RuntimeException map(@NonNull RestClientResponseException ex) {
        return map(ex, Collections.emptyMap(), null);
    }
    
    // region Helpers
    
    /**
     * Build a compact, human-readable message that includes:
     * <ul>
     *   <li>Caller hint/title</li>
     *   <li>HTTP status + reason</li>
     *   <li>Trimmed response body snippet (if any)</li>
     * </ul>
     */
    @NonNull
    public static String buildMessage(@Nullable String title, @NonNull RestClientResponseException ex) {
        StringBuilder sb = new StringBuilder(128);
        if (title != null && !title.isBlank()) {
            sb.append(title).append(" | ");
        }
        sb.append("HTTP ").append(ex.getStatusCode().value());
        if (!ex.getStatusText().isBlank()) {
            sb.append(" ").append(ex.getStatusText());
        }
        String body = safeBodySnippet(ex);
        if (!body.isBlank()) {
            sb.append(" | Body: ").append(body);
        }
        return sb.toString();
    }
    
    /**
     * Get a safe snippet of the response body to include in error messages.
     */
    @NonNull
    private static String safeBodySnippet(@NonNull RestClientResponseException ex) {
        byte[] bytes = ex.getResponseBodyAsByteArray();
        if (bytes.length == 0) {
            return "";
        }
        Charset cs = null;
        HttpHeaders headers = ex.getResponseHeaders();
        if (headers != null) {
            MediaType contentType = headers.getContentType();
            if (contentType != null) {
                cs = contentType.getCharset();
            }
        }
        String s = (cs != null) ? new String(bytes, cs) : ex.getResponseBodyAsString();
        if (s.isBlank()) {
            return "";
        }
        s = s.strip();
        if (s.length() > MAX_BODY_SNIPPET) {
            return s.substring(0, MAX_BODY_SNIPPET) + "...";
        }
        return s;
    }
    
    // endregion
}
