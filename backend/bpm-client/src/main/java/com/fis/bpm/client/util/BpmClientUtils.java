package com.fis.bpm.client.util;

import com.fis.bpm.client.config.properties.BpmClientProperties;
import com.fis.bpm.client.interceptor.ClientBasicAuthInterceptor;
import com.fis.security.interceptor.ClientCredentialsBearerAuthInterceptor;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.lang.NonNull;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * @author Phuc Vu Minh
 * @since 25/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BpmClientUtils {
    
    // region URL
    
    /**
     * Chuẩn hoá base URL của bpm-service (bỏ dấu '/' cuối).
     *
     * @param props BpmClientProperties
     * @return base URL đã chuẩn hoá, vd {@code http://bpm-service-api:8086}
     * @throws IllegalArgumentException nếu baseUrl rỗng
     */
    public static String normalizeBaseUrl(BpmClientProperties props) {
        Assert.isTrue(StringUtils.hasText(props.getBaseUrl()), "bpm.client.base-url must not be empty");
        return trimTrailingSlash(props.getBaseUrl());
    }
    
    /**
     * Join a base and a resource path with exactly one slash in-between.
     * Does not URL-encode (assumes inputs are already valid segments).
     */
    public static String join(String base, String path) {
        String left = trimTrailingSlash(base);
        String right = ensureLeadingSlash(path);
        return left + right;
    }
    
    // endregion
    
    // region REST Execution
    
    /**
     * Execute a REST call that returns a value. Maps {@link RestClientResponseException}
     * using {@link RestClientExceptionUtils#mapByRegistry(RestClientResponseException)}.
     *
     * @param supplier REST operation that returns a value
     * @param <T>      result type
     * @return result produced by {@code supplier}
     * @throws RuntimeException mapped domain exception when a {@link RestClientResponseException} occurs
     */
    public static <T> T exec(@NonNull Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (RestClientResponseException ex) {
            throw RestClientExceptionUtils.mapByRegistry(ex);
        }
    }
    
    /**
     * Execute a REST call with a custom exception mapper.
     * Useful when a method needs special mapping logic.
     *
     * @param supplier REST operation
     * @param mapper   custom mapper for {@link RestClientResponseException}
     * @param <T>      result type
     * @return result produced by {@code supplier}
     */
    public static <T> T exec(@NonNull Supplier<T> supplier,
                             @NonNull Function<RestClientResponseException, RuntimeException> mapper) {
        try {
            return supplier.get();
        } catch (RestClientResponseException ex) {
            throw mapper.apply(ex);
        }
    }
    
    /**
     * Execute a REST call that returns no value. Maps {@link RestClientResponseException}
     * using {@link RestClientExceptionUtils#mapByRegistry(RestClientResponseException)}.
     *
     * @param runnable REST operation that performs side-effects only
     * @throws RuntimeException mapped domain exception when a {@link RestClientResponseException} occurs
     */
    public static void run(@NonNull Runnable runnable) {
        try {
            runnable.run();
        } catch (RestClientResponseException ex) {
            throw RestClientExceptionUtils.mapByRegistry(ex);
        }
    }
    
    /**
     * Execute a void REST call with a custom exception mapper.
     *
     * @param runnable REST operation
     * @param mapper   custom mapper for {@link RestClientResponseException}
     */
    public static void run(@NonNull Runnable runnable,
                           @NonNull Function<RestClientResponseException, RuntimeException> mapper) {
        try {
            runnable.run();
        } catch (RestClientResponseException ex) {
            throw mapper.apply(ex);
        }
    }
    
    // endregion
    
    // region Auth Interceptor
    
    /**
     * Remove authentication-related interceptors from the given list.
     */
    public static void removeAuthIfPresent(@NonNull List<ClientHttpRequestInterceptor> list) {
        list.removeIf(i ->
                i instanceof ClientBasicAuthInterceptor
                        || i instanceof ClientCredentialsBearerAuthInterceptor
                        || isAuthHeaderSetter(i)
        );
    }
    
    // endregion
    
    // region Helpers
    
    private static boolean isAuthHeaderSetter(ClientHttpRequestInterceptor i) {
        // Best-effort heuristic: remove custom interceptors that always set Authorization
        String name = i.getClass().getName().toLowerCase();
        return name.contains("basicauth") || name.contains("bearer");
    }
    
    private static String trimTrailingSlash(String s) {
        if (!StringUtils.hasText(s)) {
            return "";
        }
        int len = s.length();
        return s.charAt(len - 1) == '/' ? s.substring(0, len - 1) : s;
    }
    
    private static String ensureLeadingSlash(String s) {
        if (!StringUtils.hasText(s)) {
            return "";
        }
        return s.charAt(0) == '/' ? s : '/' + s;
    }
    
    // endregion
}
