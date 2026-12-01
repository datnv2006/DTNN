package com.fis.common.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.type.TypeFactory;
import com.fis.common.exception.CloneFailedException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JsonUtils {
    
    private static ObjectMapper getObjectMapper() {
        return MapperUtils.getObjectMapper();
    }
    
    /**
     * Converts an object to its JSON string representation.
     *
     * @param object the object to convert
     * @return the JSON string representation of the object, or null if conversion fails
     */
    public static String toJson(Object object) {
        return toJson(object, getObjectMapper());
    }
    
    /**
     * Converts an object to its JSON string representation.
     *
     * @param object       the object to convert
     * @param objectMapper the ObjectMapper to use
     * @return the JSON string representation of the object, or null if conversion fails
     */
    public static String toJson(Object object, ObjectMapper objectMapper) {
        if (object == null || objectMapper == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(object);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
    
    /**
     * Converts an object to a Map<String, Object>.
     *
     * @param object the object to convert
     * @return a map representation of the object, or null if conversion fails
     */
    public static Map<String, Object> toMap(Object object) {
        if (object == null) {
            return Collections.emptyMap();
        }
        try {
            return getObjectMapper().convertValue(object, new TypeReference<>() {
            });
        } catch (IllegalArgumentException e) {
            return Collections.emptyMap();
        }
    }
    
    /**
     * Converts a JSON string to an object of the specified type.
     *
     * @param <T>  the type of the object to convert to
     * @param json the JSON string to convert
     * @param type the class of the type to convert to
     * @return an object of the specified type, or null if conversion fails
     */
    public static <T> T fromJson(String json, Class<T> type) {
        if (json == null || type == null) {
            return null;
        }
        try {
            return getObjectMapper().readValue(json, type);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
    
    /**
     * Converts a JSON string to an object of the specified type using TypeReference.
     *
     * @param <T>           the type of the object to convert to
     * @param json          the JSON string to convert
     * @param typeReference the TypeReference representing the type to convert to
     * @return an object of the specified type, or null if conversion fails
     */
    public static <T> T fromJson(String json, TypeReference<T> typeReference) {
        if (json == null || typeReference == null) {
            return null;
        }
        try {
            return getObjectMapper().readValue(json, typeReference);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
    
    /**
     * Converts a JSON byte array to an object of the specified type.
     *
     * <p>Useful when the source is a raw byte[] (e.g., Kafka message with ByteArrayDeserializer).</p>
     *
     * @param <T>   target type
     * @param bytes JSON bytes (UTF-8 by convention)
     * @param type  target class
     * @return deserialized object or {@code null} if input is invalid or conversion fails
     */
    public static <T> T fromJson(byte[] bytes, Class<T> type) {
        if (bytes == null || bytes.length == 0 || type == null) {
            return null;
        }
        try {
            return getObjectMapper().readValue(bytes, type);
        } catch (Exception e) {
            return null;
        }
    }
    
    /**
     * Converts a JSON byte array to an object using a {@link TypeReference}.
     *
     * <p>Use this for generics such as List&lt;MyType&gt; or Map&lt;String, Object&gt;.</p>
     *
     * @param <T>           target type
     * @param bytes         JSON bytes
     * @param typeReference type reference for generics
     * @return deserialized object or {@code null} if input is invalid or conversion fails
     */
    public static <T> T fromJson(byte[] bytes, TypeReference<T> typeReference) {
        if (bytes == null || bytes.length == 0 || typeReference == null) {
            return null;
        }
        try {
            return getObjectMapper().readValue(bytes, typeReference);
        } catch (Exception e) {
            return null;
        }
    }
    
    /**
     * Converts an object to a specified type.
     *
     * @param <T>        the type to convert to
     * @param object     the object to convert
     * @param targetType the target class type
     * @return the converted object of the target type
     */
    public static <T> T convertToType(Object object, Class<T> targetType) {
        try {
            return getObjectMapper().convertValue(object, targetType);
        } catch (IllegalArgumentException e) {
            log.error(e.getMessage(), e);
            return null;
        }
    }
    
    /**
     * Converts an object to a specified type.
     *
     * @param <T>        the type to convert to
     * @param object     the object to convert
     * @param targetType the TypeReference representing the type to convert to
     * @return the converted object of the target type
     */
    public static <T> T convertToType(Object object, TypeReference<T> targetType) {
        try {
            return getObjectMapper().convertValue(object, targetType);
        } catch (IllegalArgumentException e) {
            log.error(e.getMessage(), e);
            return null;
        }
    }
    
    /**
     * Checks if the provided JSON string is valid.
     *
     * @param json the JSON string to validate
     * @return true if the JSON string is valid, false otherwise
     */
    public static boolean isValidJson(String json) {
        try {
            // Attempt to parse the JSON string
            getObjectMapper().readTree(json);
            return true; // No exceptions, JSON is valid
        } catch (Exception e) {
            return false; // Exception indicates invalid JSON
        }
    }
    
    /**
     * Validates whether the given byte array is a valid JSON document.
     *
     * @param bytes JSON bytes
     * @return {@code true} if valid JSON; otherwise {@code false}
     */
    public static boolean isValidJson(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return false;
        }
        try {
            getObjectMapper().readTree(bytes);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
    
    /**
     * Minifies a JSON string by removing unnecessary whitespaces and line breaks.
     *
     * @param json the JSON string to minify
     * @return the minified JSON string
     */
    public static String minifyJson(String json) {
        try {
            ObjectMapper objectMapper = getObjectMapper();
            
            // Parse the JSON string into a tree structure
            JsonNode tree = objectMapper.readTree(json);
            
            // Write the tree structure back to a string in compact format
            return objectMapper.writeValueAsString(tree);
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return json; // Return the original string in case of an error
        }
    }
    
    /**
     * Get the JavaType for a given object.
     *
     * @param source the source object
     * @param <T>    the type of the object
     * @return the JavaType of the source object
     */
    public static <T> JavaType getJavaType(T source) {
        if (source == null) {
            throw new IllegalArgumentException("Source object cannot be null.");
        }
        
        TypeFactory typeFactory = getObjectMapper().getTypeFactory();
        return typeFactory.constructType(source.getClass());
    }
    
    /**
     * Clones an object deeply by serializing to JSON and deserializing.
     *
     * @param source the object to clone
     * @param <T>    the type of the object
     * @return a deep-cloned object
     * @throws CloneFailedException if cloning fails
     */
    public static <T> T clone(T source) {
        if (source == null) {
            return null;
        }
        
        try {
            ObjectMapper objectMapper = getObjectMapper();
            String json = objectMapper.writeValueAsString(source);
            return objectMapper.readValue(json, getJavaType(source));
        } catch (JsonProcessingException e) {
            throw new CloneFailedException("Cloning failed due to JSON processing error", e);
        }
    }
}
