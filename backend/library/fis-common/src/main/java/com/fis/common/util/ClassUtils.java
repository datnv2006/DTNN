package com.fis.common.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.reflect.ConstructorUtils;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.apache.commons.lang3.reflect.MethodUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.annotation.Annotation;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static org.springframework.util.ClassUtils.isPresent;
import static org.springframework.util.ClassUtils.resolveClassName;

/**
 * @author Phuc Vu Minh
 * @since 16/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClassUtils {
    
    private static final List<String> ALLOWED_PACKAGES = List.of(
            "com.fis.",
            "org.springframework.",
            "org.springframework.boot.",
            "org.springframework.data.",
            "org.springframework.security.",
            "org.springframework.cloud.",
            "jakarta.",
            "javax.",
            "java.",
            "org.slf4j.",
            "ch.qos.logback.",
            "org.hibernate.",
            "com.fasterxml.jackson.",
            "tools.jackson."
    );
    
    // region Class Existence & Loading
    
    /**
     * Get the default ClassLoader (thread-context first, otherwise this class' loader).
     *
     * @return a non-null ClassLoader
     */
    public static ClassLoader getDefaultClassLoader() {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        return (cl != null) ? cl : ClassUtils.class.getClassLoader();
    }
    
    /**
     * Check if a class exists by name.
     */
    public static boolean exists(String className) {
        return isPresent(className, getDefaultClassLoader());
    }
    
    /**
     * Load class by name.
     */
    public static Class<?> load(String className) {
        return resolveClassName(className, getDefaultClassLoader());
    }
    
    /**
     * Ensure the given class is loaded (optionally initialize static blocks).
     *
     * @return the same Class for chaining
     */
    public static <T> Class<T> ensureLoaded(Class<T> type, boolean initialize) {
        Objects.requireNonNull(type, "type");
        
        String name = type.getName();
        for (String prefix : ALLOWED_PACKAGES) {
            if (name.startsWith(prefix)) {
                throw new IllegalArgumentException("Class not allowed: " + name);
            }
        }
        
        if (initialize) {
            try {
                MethodHandles.lookup().ensureInitialized(type);
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException("Cannot initialize class: " + type.getName(), ex);
            }
        }
        
        return type;
    }
    
    // endregion
    
    // region Instantiation
    
    /**
     * Instantiate a class via its no-arg constructor.
     */
    public static <T> T newInstance(Class<T> type) {
        // Spring's BeanUtils handles accessibility and concise errors
        return BeanUtils.instantiateClass(type);
    }
    
    /**
     * Instantiate by class name (no-arg constructor).
     */
    @SuppressWarnings("unchecked")
    public static <T> T newInstance(String className) {
        Class<?> clazz = load(className);
        return (T) newInstance(clazz);
    }
    
    /**
     * Create new instance via best-matching constructor (varargs).
     */
    public static <T> T newInstance(Class<T> type, Object... args) {
        try {
            return ConstructorUtils.invokeConstructor(type, args);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot instantiate " + type.getName(), e);
        }
    }
    
    /**
     * Instantiate using an explicit constructor signature.
     *
     * @param type       target class
     * @param paramTypes constructor parameter types
     * @param args       constructor arguments
     */
    public static <T> T newInstance(Class<T> type, Class<?>[] paramTypes, Object... args) {
        try {
            Constructor<T> ctor = type.getDeclaredConstructor(paramTypes);
            return ctor.newInstance(args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot instantiate " + type.getName(), e);
        }
    }
    
    /**
     * Try to instantiate and return Optional.empty() on failure (useful for optional deps).
     */
    public static <T> Optional<T> tryNewInstance(Class<T> type) {
        try {
            return Optional.of(newInstance(type));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }
    
    // endregion
    
    // region Method Lookups & Invocation
    
    /**
     * Find a method (including private methods) by name and parameter types.
     * Returns null if not found.
     */
    public static Method findMethod(Class<?> type, String name, Class<?>... paramTypes) {
        return ReflectionUtils.findMethod(type, name, paramTypes);
    }
    
    /**
     * Invoke instance method by name with best-matching parameters.
     *
     * @return method return value (or null for void)
     */
    public static Object invoke(Object target, String methodName, Object... args) {
        try {
            return MethodUtils.invokeMethod(target, true, methodName, args);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Cannot invoke " + target.getClass().getName() + "#" + methodName, e);
        }
    }
    
    /**
     * Invoke instance method by name with explicit parameter types (disambiguates overloads).
     */
    public static Object invoke(Object target, String methodName, Class<?>[] paramTypes, Object[] args) {
        try {
            return MethodUtils.invokeMethod(target, true, methodName, paramTypes, args);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Cannot invoke " + target.getClass().getName() + "#" + methodName, e);
        }
    }
    
    /**
     * Invoke static method by name with best-matching parameters.
     */
    public static Object invokeStatic(Class<?> type, String methodName, Object... args) {
        try {
            return MethodUtils.invokeStaticMethod(type, methodName, args);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Cannot invoke static " + type.getName() + "." + methodName, e);
        }
    }
    
    /**
     * Derive parameter types from given varargs.
     */
    public static Class<?>[] getParamTypes(Object... args) {
        if (args == null || args.length == 0) {
            return new Class<?>[0];
        }
        
        Class<?>[] types = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            types[i] = (args[i] == null) ? null : args[i].getClass();
        }
        return types;
    }
    
    // endregion
    
    // region Field Access
    
    /**
     * Get a declared/inherited field by name (private allowed).
     */
    public static Field findField(Class<?> type, String fieldName) {
        return ReflectionUtils.findField(type, fieldName);
    }
    
    /**
     * Read a field (private allowed).
     */
    @SuppressWarnings("unchecked")
    public static <T> T getFieldValue(Object target, String fieldName) {
        try {
            return (T) FieldUtils.readField(target, fieldName, true);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read field: " + fieldName, e);
        }
    }
    
    /**
     * Write a field (private allowed).
     */
    public static void setFieldValue(Object target, String fieldName, Object value) {
        try {
            FieldUtils.writeField(target, fieldName, value, true);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot write field: " + fieldName, e);
        }
    }
    
    /**
     * Get all declared & inherited fields (private included).
     */
    public static List<Field> getAllFields(Class<?> type) {
        return FieldUtils.getAllFieldsList(type);
    }
    
    // endregion
    
    // region Annotations
    
    /**
     * Check whether the class has the given annotation considering meta-annotations and hierarchy.
     */
    public static boolean hasAnnotation(Class<?> type, Class<? extends Annotation> annotationType) {
        return AnnotatedElementUtils.hasAnnotation(type, annotationType);
    }
    
    /**
     * Check annotation by class name.
     */
    public static boolean hasAnnotation(String className, Class<? extends Annotation> annotationType) {
        return hasAnnotation(load(className), annotationType);
    }
    
    /**
     * Check whether the class directly declares the annotation (no meta, no search in parents unless @Inherited).
     */
    public static boolean hasDirectAnnotation(Class<?> type, Class<? extends Annotation> annotationType) {
        return type.isAnnotationPresent(annotationType);
    }
    
    // endregion
    
    // region Type Relations: Implements / Inheritance / Assignability
    
    /**
     * Does {@code type} implement the given interface?
     */
    public static boolean implementsInterface(Class<?> type, Class<?> iface) {
        return iface.isInterface() && iface.isAssignableFrom(type);
    }
    
    /**
     * Is {@code candidate} a subclass of (or the same as) {@code parentOrInterface}?
     * Works for both classes and interfaces.
     */
    public static boolean isSubclassOrImplements(Class<?> candidate, Class<?> parentOrInterface) {
        return parentOrInterface.isAssignableFrom(candidate);
    }
    
    /**
     * Is {@code candidate} a strict subclass/implementation (excluding exact same type)?
     */
    public static boolean isStrictSubclassOrImplements(Class<?> candidate, Class<?> parentOrInterface) {
        return candidate != parentOrInterface && parentOrInterface.isAssignableFrom(candidate);
    }
    
    // endregion
    
    // region Names & Identity
    
    /**
     * Human-friendly simple name (e.g. "String", "String[]").
     */
    public static String simpleName(Class<?> type) {
        return type.getSimpleName();
    }
    
    /**
     * Human-friendly simple name (e.g. "String", "String[]").
     */
    public static String simpleName(Object instance) {
        return simpleName(instance.getClass());
    }
    
    /**
     * Human-friendly full name (canonical if available, else binary name).
     * For arrays, returns e.g. "java.lang.String[]".
     */
    public static String fullName(Class<?> type) {
        String canonical = type.getCanonicalName();
        return canonical != null ? canonical : type.getName();
    }
    
    /**
     * Human-friendly full name (canonical if available, else binary name).
     * For arrays, returns e.g. "java.lang.String[]".
     */
    public static String fullName(Object instance) {
        return fullName(instance.getClass());
    }
    
    /**
     * Get runtime identity string like default Object#toString:
     * "com.example.MyClass@1a2b3c".
     */
    public static String objectId(Object obj) {
        if (obj == null) {
            return "null";
        }
        return obj.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(obj));
    }
    
    // endregion
}
