package com.fis.common.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.SerializationUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;

import java.beans.PropertyDescriptor;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ObjectUtils {
    
    // region Clone / Copy Properties
    
    /**
     * Clones an object deeply using Java's serialization mechanism.
     *
     * @param source the object to clone
     * @param <T>    the type of the object
     * @return a deep-cloned object
     */
    public static <T extends Serializable> T clone(T source) {
        return SerializationUtils.clone(source);
    }
    
    /**
     * Copy properties from source object to target object.
     *
     * @param source the source object
     * @param target the target object
     * @throws IllegalArgumentException if source or target is null
     */
    public static void copyProperties(Object source, Object target) {
        if (source == null || target == null) {
            throw new IllegalArgumentException("Source and target must not be null");
        }
        BeanUtils.copyProperties(source, target);
    }
    
    /**
     * Copy all properties from source to target,
     * while excluding specific properties explicitly.
     *
     * @param source       the source object
     * @param target       the target object
     * @param excludeProps properties to always ignore
     * @throws IllegalArgumentException if source or target is null
     */
    public static void copyProperties(Object source, Object target, String... excludeProps) {
        if (source == null || target == null) {
            throw new IllegalArgumentException("Source and target must not be null");
        }
        BeanUtils.copyProperties(source, target, excludeProps);
    }
    
    /**
     * Copy only non-null properties from source to target.
     */
    public static void copyNonNullProperties(Object source, Object target) {
        BeanUtils.copyProperties(source, target, nullPropertyNames(source));
    }
    
    private static String[] nullPropertyNames(Object source) {
        BeanWrapper src = new BeanWrapperImpl(source);
        List<String> nulls = new ArrayList<>();
        for (PropertyDescriptor pd : src.getPropertyDescriptors()) {
            if ("class".equals(pd.getName())) {
                continue;
            }
            
            Object val = src.getPropertyValue(pd.getName());
            if (val == null) {
                nulls.add(pd.getName());
            }
        }
        
        return nulls.toArray(String[]::new);
    }
    
    // endregion
    
    // region Cast
    
    /**
     * Casts the given object to the specified target type.
     *
     * @param value the object to cast (may be {@code null})
     * @param type  the class object representing the target type
     * @param <T>   the target type
     * @return the casted object, or {@code null} if input is null
     * @throws ClassCastException if the object is not of the specified type
     */
    public static <T> T cast(Object value, Class<T> type) {
        if (value == null) {
            return null;
        }
        return type.cast(value);
    }
    
    /**
     * Safely cast an object to the given type (no exception).
     *
     * @param value source object (nullable)
     * @param type  target class (nullable)
     * @param <T>   target type
     * @return casted value if instance of type; otherwise {@code null}. Also {@code null} if value/type is {@code null}.
     */
    public static <T> T safeCast(Object value, Class<T> type) {
        if (value == null || type == null) {
            return null;
        }
        return type.isInstance(value) ? type.cast(value) : null;
    }
    
    /**
     * Safely cast with a default fallback (no exception).
     *
     * @param value        source object (nullable)
     * @param type         target class (nullable)
     * @param defaultValue value to return when cast fails or inputs are null
     * @param <T>          target type
     * @return casted value or {@code defaultValue} when not instance of type
     */
    public static <T> T castOrDefault(Object value, Class<T> type, T defaultValue) {
        T casted = safeCast(value, type);
        return casted != null ? casted : defaultValue;
    }
    
    /**
     * Try to cast without throwing, wrapped in {@link Optional}.
     *
     * @param value source object (nullable)
     * @param type  target class (nullable)
     * @param <T>   target type
     * @return {@code Optional.of(casted)} if successful; {@code Optional.empty()} otherwise
     */
    public static <T> Optional<T> tryCast(Object value, Class<T> type) {
        T casted = safeCast(value, type);
        return Optional.ofNullable(casted);
    }
    
    // endregion
    
    /**
     * Set a value to the target field if the new value is not null.
     *
     * @param newValue the new value to set
     * @param setter   the setter method for the target field
     * @param <T>      the type of the value
     */
    public static <T> void setIfNotNull(T newValue, Consumer<T> setter) {
        if (newValue != null) {
            setter.accept(newValue);
        }
    }
}
