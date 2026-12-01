package com.fis.bpm.client.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fis.bpm.client.dto.VariableValueDto;
import com.fis.common.constants.DateTimeConstants;
import com.fis.common.util.MapperUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.beans.IntrospectionException;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * @author Phuc Vu Minh
 * @since 01/10/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VariableUtils {
    
    private static final String BEAN_NOT_NULL = "bean must not be null";
    /** Sentinel: getter threw, so the property is skipped (distinct from a legitimate null value). */
    private static final Object UNREADABLE = new Object();
    /**
     * Camunda's preferred date-time format for REST "Date" variables: yyyy-MM-dd'T'HH:mm:ss.SSSZ
     * (e.g., 2025-09-30T14:12:34.123+0700)
     */
    private static final DateTimeFormatter CAMUNDA_DATE_FMT = DateTimeFormatter.ofPattern(DateTimeConstants.FORMAT_DATE_TIME_ISO_WITH_TZ_NO_COLON);
    
    // region Public API
    
    /**
     * Convert a map of plain values into a map of {@code VariableValueDto}.
     *
     * @param input map of variable name to plain Java values
     * @return map of variable name to typed Camunda variables
     * @throws IllegalArgumentException if {@code input} is null
     */
    public static Map<String, VariableValueDto> fromMap(Map<String, ?> input) {
        Objects.requireNonNull(input, "input map must not be null");
        Map<String, VariableValueDto> out = new LinkedHashMap<>();
        for (Map.Entry<String, ?> e : input.entrySet()) {
            String name = e.getKey();
            Object value = e.getValue();
            out.put(name, toVariable(value));
        }
        return out;
    }
    
    /**
     * Create variables from name-value pairs: {@code "a", 1, "b", true, ...}.
     *
     * @param nameValuePairs even-length array: name(String), value(Object)...
     * @return map of variable name to typed Camunda variables
     * @throws IllegalArgumentException if length is odd or a name is not String
     */
    public static Map<String, VariableValueDto> fromPairs(Object... nameValuePairs) {
        if (nameValuePairs == null || nameValuePairs.length == 0) {
            return Collections.emptyMap();
        }
        if (nameValuePairs.length % 2 != 0) {
            throw new IllegalArgumentException("Pairs length must be even: name, value, ...");
        }
        Map<String, VariableValueDto> out = new LinkedHashMap<>();
        for (int i = 0; i < nameValuePairs.length; i += 2) {
            Object k = nameValuePairs[i];
            Object v = nameValuePairs[i + 1];
            if (!(k instanceof String)) {
                throw new IllegalArgumentException("Variable name must be String at index " + i);
            }
            out.put((String) k, toVariable(v));
        }
        return out;
    }
    
    /**
     * Flatten a Java bean (POJO/record) into variables by property name.
     * <p>
     * Only readable properties are included. By default, {@code null} properties are skipped.
     * </p>
     *
     * @param bean         the source object (POJO/record)
     * @param includeNulls whether to include {@code null} properties as Camunda "Null" variables
     * @return map of variable name to typed Camunda variables
     * @throws IllegalArgumentException if {@code bean} is null
     */
    public static Map<String, VariableValueDto> fromBean(Object bean, boolean includeNulls) {
        Objects.requireNonNull(bean, BEAN_NOT_NULL);
        return fromBeanInternal(bean, includeNulls, null);
    }
    
    /**
     * Convert only selected bean properties to Camunda variables.
     * Property names are JavaBeans names (e.g., "customerId", "createdAt").
     *
     * @param bean           source POJO/record (not null)
     * @param includeNulls   include {@code null} values as type "Null"
     * @param includedFields property names to include; if empty, returns an empty map
     * @return map of variable name to typed Camunda variables
     * @throws IllegalArgumentException if {@code bean} or {@code includedFields} is null
     */
    public static Map<String, VariableValueDto> fromBean(Object bean,
                                                         boolean includeNulls,
                                                         Collection<String> includedFields) {
        Objects.requireNonNull(bean, BEAN_NOT_NULL);
        Objects.requireNonNull(includedFields, "includedFields must not be null");
        if (includedFields.isEmpty()) {
            return Collections.emptyMap();
        }
        
        // Use HashSet for O(1) membership checks
        Set<String> includes = new HashSet<>(includedFields);
        return fromBeanInternal(bean, includeNulls, includes);
    }
    
    /**
     * Varargs convenience overload for selecting bean properties.
     *
     * @param bean           source POJO/record (not null)
     * @param includeNulls   include {@code null} values as type "Null"
     * @param includedFields property names to include
     * @return map of variable name to typed Camunda variables
     * @throws IllegalArgumentException if {@code bean} is null
     */
    public static Map<String, VariableValueDto> fromBean(Object bean,
                                                         boolean includeNulls,
                                                         String... includedFields) {
        Objects.requireNonNull(bean, BEAN_NOT_NULL);
        if (includedFields == null || includedFields.length == 0) {
            return Collections.emptyMap();
        }
        return fromBean(bean, includeNulls, Arrays.asList(includedFields));
    }
    
    /**
     * Wrap any object as a single JSON variable with the given name.
     * Useful when you want to send a whole DTO as one variable.
     *
     * @param name  variable name
     * @param value any object
     * @return singleton map name -&gt; Json VariableValueDto
     */
    public static Map<String, VariableValueDto> singleJson(String name, Object value) {
        Objects.requireNonNull(name, "name must not be null");
        Map<String, VariableValueDto> out = LinkedHashMap.newLinkedHashMap(1);
        out.put(name, toJsonVariable(value));
        return out;
    }
    
    // endregion
    
    // region Core Wrapping
    
    /**
     * Convert a single Java value to a typed {@link VariableValueDto}.
     * Keeps method simple to satisfy cyclomatic complexity constraints.
     *
     * @param value plain Java value
     * @return typed variable
     */
    public static VariableValueDto toVariable(Object value) {
        if (value == null) {
            return VariableValueDto.builder().value(null).type("Null").build();
        }
        if (value instanceof String) {
            return VariableValueDto.builder().value(value).type("String").build();
        }
        if (value instanceof Boolean) {
            return VariableValueDto.builder().value(value).type("Boolean").build();
        }
        if (isIntegerLike(value)) {
            return integerVariable(value);
        }
        if (isFloatingLike(value)) {
            return floatingVariable(value);
        }
        if (isTemporal(value)) {
            return dateVariable(value);
        }
        if (value instanceof byte[] byteData) {
            String base64 = Base64.getEncoder().encodeToString(byteData);
            return VariableValueDto.builder().value(base64).type("Bytes").build();
        }
        if (value instanceof BigDecimal || value instanceof BigInteger) {
            // Preserve precision / avoid overflow by defaulting to String.
            return VariableValueDto.builder().value(value.toString()).type("String").build();
        }
        // Complex types default to JSON
        return toJsonVariable(value);
    }
    
    // endregion
    
    // region Helpers
    
    /**
     * Core extractor shared by all {@code fromBean(...)} overloads.
     * <p>
     * If {@code includedNames} is {@code null}, all readable properties are exported.
     * If non-null, only properties contained in {@code includedNames} are exported.
     * </p>
     *
     * @param bean          source object (not null)
     * @param includeNulls  include {@code null} values as type "Null"
     * @param includedNames set of names to include or {@code null} to include all
     * @return map of variable name to typed Camunda variables (never null)
     */
    private static Map<String, VariableValueDto> fromBeanInternal(Object bean,
                                                                  boolean includeNulls,
                                                                  Set<String> includedNames) {
        // Fast path: nothing to include
        if (includedNames != null && includedNames.isEmpty()) {
            return Collections.emptyMap();
        }
        
        Map<String, VariableValueDto> out = new LinkedHashMap<>();
        try {
            for (PropertyDescriptor pd : Introspector.getBeanInfo(bean.getClass(), Object.class).getPropertyDescriptors()) {
                String name = pd.getName();
                
                // If selection is provided, only included names are exported; write-only props are skipped
                boolean selected = includedNames == null || includedNames.contains(name);
                if (selected && pd.getReadMethod() != null) {
                    Object value = readProperty(pd, bean);
                    if (value != UNREADABLE && (value != null || includeNulls)) {
                        // Reuse the existing single-value converter
                        out.put(name, toVariable(value));
                    }
                }
            }
        } catch (IntrospectionException ex) {
            // Fallback: if introspection fails, send the whole bean as a single JSON variable
            return singleJson("payload", bean);
        }
        return out;
    }
    
    /** Reads one bean property; returns {@link #UNREADABLE} when the getter fails (property is skipped). */
    private static Object readProperty(PropertyDescriptor pd, Object bean) {
        try {
            return pd.getReadMethod().invoke(bean);
        } catch (ReflectiveOperationException ex) {
            // Skip unreadable property to keep behavior predictable
            return UNREADABLE;
        }
    }
    
    private static boolean isIntegerLike(Object v) {
        return v instanceof Integer || v instanceof Long || v instanceof Short;
    }
    
    private static boolean isFloatingLike(Object v) {
        return v instanceof Double || v instanceof Float;
    }
    
    private static boolean isTemporal(Object v) {
        return v instanceof Date
                || v instanceof Instant
                || v instanceof LocalDate
                || v instanceof LocalDateTime
                || v instanceof OffsetDateTime
                || v instanceof ZonedDateTime;
    }
    
    private static VariableValueDto integerVariable(Object v) {
        if (v instanceof Integer) {
            return VariableValueDto.builder().value(v).type("Integer").build();
        }
        if (v instanceof Long) {
            return VariableValueDto.builder().value(v).type("Long").build();
        }
        
        // Short
        return VariableValueDto.builder().value(v).type("Short").build();
    }
    
    private static VariableValueDto floatingVariable(Object v) {
        if (v instanceof Float floatValue) {
            // Camunda uses "Double"; promote float to double.
            double d = floatValue.doubleValue();
            return VariableValueDto.builder().value(d).type("Double").build();
        }
        return VariableValueDto.builder().value(v).type("Double").build();
    }
    
    private static VariableValueDto dateVariable(Object v) {
        String text = toCamundaDateString(v);
        return VariableValueDto.builder().value(text).type("Date").build();
    }
    
    private static VariableValueDto toJsonVariable(Object value) {
        String json;
        try {
            json = MapperUtils.getObjectMapper().writeValueAsString(value);
        } catch (JsonProcessingException e) {
            // Last resort: UTF-8 string of toString()
            json = "\"" + escapeJson(value.toString()) + "\"";
        }
        Map<String, Object> info = Collections.singletonMap("serializationDataFormat", "application/json");
        return VariableValueDto.builder().value(json).type("Json").valueInfo(info).build();
    }
    
    private static String toCamundaDateString(Object temporal) {
        // Convert to OffsetDateTime then format once.
        OffsetDateTime odt = switch (temporal) {
            case Date date -> OffsetDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
            case Instant instant -> OffsetDateTime.ofInstant(instant, ZoneId.systemDefault());
            case LocalDate localDate -> localDate.atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime();
            case LocalDateTime localDateTime -> localDateTime.atZone(ZoneId.systemDefault()).toOffsetDateTime();
            case OffsetDateTime offsetDateTime -> offsetDateTime;
            case ZonedDateTime zonedDateTime -> zonedDateTime.toOffsetDateTime();
            // Fallback, but keep deterministic behavior
            case null, default -> OffsetDateTime.now(ZoneId.systemDefault());
        };
        return CAMUNDA_DATE_FMT.format(odt);
    }
    
    private static String escapeJson(String s) {
        // Minimal JSON escaping; keeps method tiny and dependency-free.
        String replaced = s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
        
        // Also normalize control chars < 0x20
        StringBuilder sb = new StringBuilder(replaced.length());
        for (int i = 0; i < replaced.length(); i++) {
            char c = replaced.charAt(i);
            if (c < 0x20) {
                sb.append(String.format("\\u%04x", (int) c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
    
    // endregion
}
