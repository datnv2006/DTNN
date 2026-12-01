package com.fis.core.util;

import com.fis.common.util.ClassUtils;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.ClientHttpRequestInterceptor;

import java.util.*;

/**
 * @author Phuc Vu Minh
 * @since 24/09/2025
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RestClientUtils {
    
    // region Interceptor Utilities
    
    /**
     * Checks whether a given interceptor type exists in the provided list.
     *
     * @param list list of interceptors, may be null
     * @param type target interceptor class
     * @return true if an interceptor of the given type exists, false otherwise
     */
    public static boolean containsClass(List<ClientHttpRequestInterceptor> list, Class<?> type) {
        if (list == null || type == null) {
            return false;
        }
        for (ClientHttpRequestInterceptor it : list) {
            if (it != null && type.isAssignableFrom(it.getClass())) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * Casts the given object to {@link ClientHttpRequestInterceptor} if possible.
     *
     * @param obj target object
     * @return interceptor instance or {@code null} if not applicable
     */
    public static ClientHttpRequestInterceptor asRequestInterceptor(Object obj) {
        return (obj instanceof ClientHttpRequestInterceptor interceptor) ? interceptor : null;
    }
    
    // endregion
    
    // region Bean & Instance Creation Utilities
    
    /**
     * Attempts to create an instance of the given fully-qualified class name.
     * <ul>
     *   <li>First, try to resolve it as a Spring bean from the ApplicationContext.</li>
     *   <li>If not found, try to instantiate via reflection.</li>
     *   <li>If both fail, return null.</li>
     * </ul>
     *
     * @param fqcn fully qualified class name
     * @return instance or {@code null} if creation fails
     */
    public static Object tryCreate(String fqcn) {
        try {
            return ApplicationContextUtils.getBeanByClassName(fqcn);
        } catch (Exception ex) {
            log.trace("Failed to get bean from ApplicationContext for class: {}", fqcn, ex);
            try {
                return ClassUtils.newInstance(fqcn);
            } catch (Exception ex2) {
                log.trace("Failed to instantiate class via reflection: {}", fqcn, ex2);
                return null;
            }
        }
    }
    
    // endregion
    
    // region Path Variable Utilities
    
    /**
     * Build an immutable single path variable map, e.g. { "id" : "123" }.
     *
     * @param name  path variable name
     * @param value path variable value (must not be null)
     * @return immutable map with a single entry
     * @throws NullPointerException if value is null
     */
    public static Map<String, Object> pathVar(String name, Object value) {
        Objects.requireNonNull(value, "path variable '" + name + "' must not be null");
        return Collections.singletonMap(name, value);
    }
    
    /**
     * Build an immutable map of multiple path variables.
     * <p>
     * Arguments must be provided as alternating key-value pairs.
     * Example:
     * <pre>{@code
     * Map<String, Object> path = RestClientUtils.pathVars(
     *         "tenantId", "abc",
     *         "id", "123"
     * );
     * }</pre>
     *
     * @param keyValuePairs alternating sequence of keys and values
     * @return immutable map containing all provided key-value pairs
     * @throws IllegalArgumentException if number of arguments is not even
     * @throws NullPointerException     if any value is null
     */
    public static Map<String, Object> pathVars(Object... keyValuePairs) {
        if (keyValuePairs.length % 2 != 0) {
            throw new IllegalArgumentException("pathVars requires even number of arguments (key, value, ...)");
        }
        Map<String, Object> map = HashMap.newHashMap(keyValuePairs.length / 2);
        for (int i = 0; i < keyValuePairs.length; i += 2) {
            String key = Objects.toString(keyValuePairs[i], null);
            Object value = keyValuePairs[i + 1];
            if (value == null) {
                throw new NullPointerException("path variable '" + key + "' must not be null");
            }
            map.put(key, value);
        }
        return Collections.unmodifiableMap(map);
    }
    
    // endregion
    
    // region Query Builder Utilities
    
    /**
     * Start a builder for query parameters.
     * <p>
     * Null values are ignored automatically.
     *
     * @return query builder instance
     */
    public static QueryBuilder query() {
        return new QueryBuilder();
    }
    
    /**
     * Builder class for query parameters.
     * Allows fluent addition of parameters while skipping null values.
     */
    @Getter
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class QueryBuilder {
        
        private final Map<String, Object> params = new HashMap<>();
        
        /**
         * Put a query parameter only if the provided value is not null.
         *
         * @param name  parameter name
         * @param value parameter value; ignored if null
         * @return this builder for fluent chaining
         */
        public QueryBuilder putIfNotNull(String name, Object value) {
            if (value != null) {
                params.put(name, value);
            }
            return this;
        }
        
        /**
         * Put a query parameter only if the provided text value has non-blank content.
         *
         * @param name  parameter name
         * @param value parameter value; ignored if null, empty, or blank
         * @return this builder for fluent chaining
         */
        public QueryBuilder putIfHasText(String name, String value) {
            if (value != null && !value.trim().isEmpty()) {
                params.put(name, value.trim());
            }
            return this;
        }
        
        /**
         * Build an immutable map of all query parameters.
         *
         * @return immutable query map (possibly empty)
         */
        public Map<String, Object> build() {
            return Map.copyOf(params);
        }
    }
    
    // endregion
}
