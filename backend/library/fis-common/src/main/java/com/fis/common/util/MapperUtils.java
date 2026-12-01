package com.fis.common.util;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.json.JsonReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule;
import com.fis.common.constants.DateTimeConstants;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.text.SimpleDateFormat;
import java.time.ZoneId;
import java.util.TimeZone;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MapperUtils {
    
    private static final class ObjectMapperHolder {
        private static final ObjectMapper MAPPER = createObjectMapper(true, false, null, null);
    }
    
    /**
     * Get ObjectMapper with default date formats.
     *
     * @return a configured ObjectMapper instance
     */
    public static ObjectMapper getObjectMapper() {
        return ObjectMapperHolder.MAPPER;
    }
    
    /**
     * Creates and configures an ObjectMapper instance.
     *
     * @param addJavaTimeModule whether to include JavaTimeModule for date-time serialization/deserialization
     * @param setVisibility     whether to set custom visibility settings
     * @param dateFormat        custom date format for LocalDate (optional)
     * @param dateTimeFormat    custom date-time format for LocalDateTime (optional)
     * @return a configured ObjectMapper instance
     */
    public static ObjectMapper createObjectMapper(
            boolean addJavaTimeModule,
            boolean setVisibility,
            String dateFormat,
            String dateTimeFormat
    ) {
        ObjectMapper mapper = JsonMapper.builder()
                // Allow unescaped control characters (e.g., newline characters) in JSON
                .enable(JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS)
                // Allow the use of backslashes to escape any character
                .enable(JsonReadFeature.ALLOW_BACKSLASH_ESCAPING_ANY_CHARACTER)
                // Allow single quotes in JSON, in addition to standard double quotes
                .enable(JsonReadFeature.ALLOW_SINGLE_QUOTES)
                // Throw an error if there are trailing tokens after JSON deserialization
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                // Allow case-insensitive matching for enums
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
                // Do not throw an error when a property in JSON is ignored with @JsonIgnore in the object
                .configure(DeserializationFeature.FAIL_ON_IGNORED_PROPERTIES, false)
                // Do not throw an error when JSON contains properties that are not mapped in the object
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                // Do not throw an error when the object has no properties (empty bean)
                .configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false)
                // Write enums as strings (enum names) instead of numeric ordinal values
                .configure(SerializationFeature.WRITE_ENUMS_USING_TO_STRING, true)
                // Read enums from strings (enum names) instead of numeric ordinal values
                .configure(DeserializationFeature.READ_ENUMS_USING_TO_STRING, true)
                // Map unknown enum values to null instead of throwing an error
                .configure(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL, true)
                // Exclude properties with null values from JSON when serializing
                .serializationInclusion(JsonInclude.Include.NON_NULL)
                .build();
        
        if (setVisibility) {
            // Set visibility for all properties to NONE (hide all properties by default)
            mapper.setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE)
                    // Set visibility for constructors and factory methods to DEFAULT (use Jackson's default setting, typically PUBLIC)
                    .setVisibility(PropertyAccessor.CREATOR, JsonAutoDetect.Visibility.DEFAULT)
                    // Set visibility for fields (instance variables) to ANY (allow access to all fields, regardless of private/public modifiers)
                    .setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);
        }
        
        // Add JavaTimeModule for custom date-time formatting
        if (addJavaTimeModule) {
            addJavaTimeModule(mapper, dateFormat, dateTimeFormat);
        }
        
        registerModule(mapper);
        
        return mapper;
    }
    
    /**
     * Create a copy of the default ObjectMapper instance.
     * <p>
     * This copy has the same configuration as {@link #getObjectMapper()},
     * but is a separate instance so changes will not affect the shared singleton.
     *
     * @return a new ObjectMapper copied from the default instance
     */
    public static ObjectMapper copyObjectMapper() {
        return ObjectMapperHolder.MAPPER.copy();
    }
    
    // region Helpers
    
    private static void registerModule(ObjectMapper mapper) {
        // Register the ParameterNamesModule to support restoring parameter names from bytecode
        mapper.registerModule(new ParameterNamesModule())
                // Register the Jdk8Module to support Java 8 types like Optional
                .registerModule(new Jdk8Module())
                // Disable writing dates as timestamps, use ISO or custom format instead
                .configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false)
                // Set the default date-time format
                .setDateFormat(new SimpleDateFormat(DateTimeConstants.FORMAT_DATE_TIME_SLASH_24H))
                // Set the default time zone to "Asia/Ho_Chi_Minh" (UTC+7) for date-time handling
                .setTimeZone(TimeZone.getTimeZone(ZoneId.systemDefault()));
    }
    
    private static void addJavaTimeModule(ObjectMapper mapper, String dateFormat, String dateTimeFormat) {
        JavaTimeModule javaTimeModule = DateTimeUtils.createJavaTimeModule(
                dateFormat != null ? dateFormat : DateTimeConstants.FORMAT_DATE_SLASH,
                dateTimeFormat != null ? dateTimeFormat : DateTimeConstants.FORMAT_DATE_TIME_SLASH_24H
        );
        mapper.registerModule(javaTimeModule);
    }
    
    // endregion
}
