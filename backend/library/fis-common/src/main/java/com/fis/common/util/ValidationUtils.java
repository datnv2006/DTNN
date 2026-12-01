package com.fis.common.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;
import org.springframework.util.ObjectUtils;
import org.springframework.util.StringUtils;

import java.lang.reflect.Array;
import java.util.*;
import java.util.regex.Pattern;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ValidationUtils {
    
    // region String Checks
    
    /**
     * Checks if a string is null or empty (no char). Whitespace is considered non-empty.
     *
     * @param str the string to check
     * @return true if null or length == 0
     */
    public static boolean isNullOrEmpty(String str) {
        return !StringUtils.hasLength(str);
    }
    
    /**
     * Checks if a string is null or blank (only whitespace).
     *
     * @param str the string to check
     * @return true if null or contains only whitespace
     */
    public static boolean isBlank(String str) {
        return !StringUtils.hasText(str);
    }
    
    /**
     * Checks if a string is null or blank (only whitespace). Alias of {@link #isBlank(String)}.
     *
     * @param str the string to check
     * @return true if null or contains only whitespace
     */
    public static boolean isNullOrBlank(String str) {
        return !StringUtils.hasText(str);
    }
    
    /**
     * Opposite of {@link #isBlank(String)}.
     *
     * @param str the string to check
     * @return true if has at least one non-whitespace character
     */
    public static boolean hasText(String str) {
        return StringUtils.hasText(str);
    }
    
    /**
     * Trims whitespace; returns {@code null} if result is empty after trim.
     *
     * @param str input string (nullable)
     * @return trimmed string or null if empty
     */
    public static String trimToNull(String str) {
        String trimmed = str.strip();
        return StringUtils.hasLength(trimmed) ? trimmed : null;
    }
    
    /**
     * Returns null if input is null or empty (no char). Does not trim.
     *
     * @param str input string
     * @return str or null
     */
    public static String nullIfEmpty(String str) {
        return StringUtils.hasLength(str) ? str : null;
    }
    
    // endregion
    
    // region Collection / Map Checks
    
    /**
     * Checks if a given list is null or empty.
     *
     * @param list the list to check
     * @return true if the list is null or empty, otherwise false
     */
    public static boolean isNullOrEmpty(List<?> list) {
        return CollectionUtils.isEmpty(list);
    }
    
    /**
     * Checks if a given map is null or empty.
     *
     * @param map the map to check
     * @return true if the map is null or empty, otherwise false
     */
    public static boolean isNullOrEmpty(Map<?, ?> map) {
        return CollectionUtils.isEmpty(map);
    }
    
    /**
     * Checks if a given set is null or empty.
     *
     * @param set the set to check
     * @return true if the set is null or empty, otherwise false
     */
    public static boolean isNullOrEmpty(Set<?> set) {
        return CollectionUtils.isEmpty(set);
    }
    
    /**
     * Checks if a given collection is null or empty.
     *
     * @param collection the collection to check
     * @return true if the collection is null or empty, otherwise false
     */
    public static boolean isNullOrEmpty(Collection<?> collection) {
        return CollectionUtils.isEmpty(collection);
    }
    
    /**
     * Returns an unmodifiable empty list if input is null.
     *
     * @param list nullable list
     * @param <T>  element type
     * @return list or emptyList
     */
    public static <T> List<T> emptyIfNull(List<T> list) {
        return list != null ? list : Collections.emptyList();
    }
    
    /**
     * Returns an unmodifiable empty set if input is null.
     *
     * @param set nullable set
     * @param <T> element type
     * @return set or emptySet
     */
    public static <T> Set<T> emptyIfNull(Set<T> set) {
        return set != null ? set : Collections.emptySet();
    }
    
    /**
     * Returns an unmodifiable empty map if input is null.
     *
     * @param map nullable map
     * @param <K> key type
     * @param <V> value type
     * @return map or emptyMap
     */
    public static <K, V> Map<K, V> emptyIfNull(Map<K, V> map) {
        return map != null ? map : Collections.emptyMap();
    }
    
    // endregion
    
    // region Array / Object Checks
    
    /**
     * Checks if a given array is null or empty.
     *
     * @param array the array to check
     * @return true if the array is null or empty, otherwise false
     */
    public static boolean isNullOrEmpty(Object[] array) {
        return ObjectUtils.isEmpty(array);
    }
    
    /**
     * Generic emptiness check (null, empty array/collection/map, empty CharSequence).
     *
     * @param obj any object
     * @return true if considered empty
     */
    public static boolean isEmpty(Object obj) {
        return ObjectUtils.isEmpty(obj);
    }
    
    /**
     * Checks if an object is null.
     *
     * @param obj the object to check
     * @return true if the object is null, otherwise false
     */
    public static boolean isNull(Object obj) {
        return Objects.isNull(obj);
    }
    
    /**
     * @return true if any argument is null.
     */
    public static boolean anyNull(Object... values) {
        if (ObjectUtils.isEmpty(values)) {
            return true;
        }
        
        for (Object v : values) {
            if (v == null) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * @return true if no argument is null.
     */
    public static boolean noneNull(Object... values) {
        return !anyNull(values);
    }
    
    /**
     * Checks whether an object is null or considered empty.
     * <p>
     * Supports:
     * <ul>
     *   <li>null → true</li>
     *   <li>CharSequence → isEmpty()</li>
     *   <li>Collection/Map → isEmpty()</li>
     *   <li>Array → length == 0</li>
     *   <li>Optional → isEmpty()</li>
     *   <li>Others → false</li>
     * </ul>
     *
     * @param obj the object to check
     * @return true if null or empty
     */
    public static boolean isNullOrEmpty(Object obj) {
        if (obj == null) {
            return true;
        }
        if (obj instanceof CharSequence cs) {
            return cs.isEmpty();
        }
        if (obj instanceof Collection<?> col) {
            return col.isEmpty();
        }
        if (obj instanceof Map<?, ?> map) {
            return map.isEmpty();
        }
        if (obj.getClass().isArray()) {
            return Array.getLength(obj) == 0;
        }
        if (obj instanceof Optional<?> opt) {
            return opt.isEmpty();
        }
        return false;
    }
    
    /**
     * Null-safe equality.
     *
     * @param a left
     * @param b right
     * @return true if equal (handles arrays deeply)
     */
    public static boolean nullSafeEquals(Object a, Object b) {
        return ObjectUtils.nullSafeEquals(a, b);
    }
    
    /**
     * Null-safe toString.
     *
     * @param obj value
     * @return string representation, never null
     */
    public static String nullSafeToString(Object obj) {
        return ObjectUtils.nullSafeToString(obj);
    }
    
    // endregion
    
    // region Preconditions
    
    /**
     * Requires the given string to have text; otherwise throws {@link IllegalArgumentException}.
     *
     * @param str     input
     * @param message exception message
     * @return the same string for fluent usage
     */
    public static String requireHasText(String str, String message) {
        Assert.hasText(str, message);
        return str;
    }
    
    /**
     * Requires the given object to be non-null; otherwise throws {@link NullPointerException}.
     *
     * @param obj     input
     * @param message exception message
     * @param <T>     type
     * @return the same object for fluent usage
     */
    public static <T> T requireNonNull(T obj, String message) {
        return Objects.requireNonNull(obj, message);
    }
    
    /**
     * Validates that the given object is not null or empty.
     *
     * @param <T>     object type
     * @param obj     object to check
     * @param message exception message if validation fails
     * @return the same object if valid
     * @throws IllegalArgumentException if {@code obj} is null or empty
     */
    public static <T> T requireNonEmpty(T obj, String message) {
        if (isNullOrEmpty(obj)) {
            throw new IllegalArgumentException(message);
        }
        return obj;
    }
    
    // endregion

    /**
     * check String is uuid
     * @param input
     * @return
     */
    public static boolean isUUIDString(String input) {
        Pattern pattern = Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
        return pattern.matcher(input).matches();
    }

}
