package com.fis.common.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.PropertyAccessor;
import org.springframework.beans.PropertyAccessorFactory;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.MergedAnnotation;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.util.Assert;

import java.beans.FeatureDescriptor;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ReflectionUtils {
    
    // region Bean / Property
    
    /**
     * Read nested bean property, e.g. "address.city". Returns null if path missing.
     */
    public static Object getProperty(Object bean, String path) {
        Assert.notNull(bean, Msg.BEAN_NOT_NULL);
        Assert.hasText(path, Msg.PATH_NOT_BLANK);
        PropertyAccessor acc = PropertyAccessorFactory.forBeanPropertyAccess(bean);
        return acc.getPropertyValue(path);
    }
    
    /**
     * Set nested bean property, e.g. "address.city".
     * Performs simple type conversion when applicable.
     */
    public static void setProperty(Object bean, String path, Object value) {
        Assert.notNull(bean, Msg.BEAN_NOT_NULL);
        Assert.hasText(path, Msg.PATH_NOT_BLANK);
        rejectClassLoaderPath(path);
        PropertyAccessor acc = PropertyAccessorFactory.forBeanPropertyAccess(bean);
        acc.setPropertyValue(path, value); // NOSONAR java:S4512 — path qua rejectClassLoaderPath (chặn class/classLoader/protectionDomain)
    }
    
    /**
     * Block paths that traverse into {@code Object.getClass()} (e.g. {@code class.classLoader.*}),
     * the classic BeanWrapper class-loader manipulation vector.
     */
    private static void rejectClassLoaderPath(String path) {
        for (String segment : path.split("[.\\[\\]]")) {
            if ("class".equalsIgnoreCase(segment) || "classLoader".equalsIgnoreCase(segment)
                    || "protectionDomain".equalsIgnoreCase(segment)) {
                throw new IllegalArgumentException("Property path not allowed: " + path);
            }
        }
    }

    /**
     * List readable bean property names (has getter).
     */
    public static List<String> listReadableProperties(Class<?> type) {
        Assert.notNull(type, Msg.TYPE_NOT_NULL);
        return Arrays.stream(BeanUtils.getPropertyDescriptors(type))
                .filter(pd -> pd.getReadMethod() != null && !"class".equals(pd.getName()))
                .map(FeatureDescriptor::getName)
                .toList();
    }
    
    /**
     * List writable bean property names (has setter).
     */
    public static List<String> listWritableProperties(Class<?> type) {
        Assert.notNull(type, Msg.TYPE_NOT_NULL);
        return Arrays.stream(BeanUtils.getPropertyDescriptors(type))
                .filter(pd -> pd.getWriteMethod() != null)
                .map(FeatureDescriptor::getName)
                .toList();
    }
    
    // endregion
    
    // region Annotations
    
    /**
     * Check if annotated element (class/method/field) has an annotation,
     * considering meta-annotations and inheritance (Spring-aware).
     */
    public static boolean hasAnnotation(AnnotatedElement element, Class<? extends Annotation> annoType) {
        Assert.notNull(element, Msg.ELEMENT_NOT_NULL);
        Assert.notNull(annoType, Msg.ANNO_TYPE_NOT_NULL);
        return AnnotatedElementUtils.hasAnnotation(element, annoType);
    }
    
    /**
     * Get merged annotation instance if present.
     */
    public static <A extends Annotation> Optional<A> getMergedAnnotation(AnnotatedElement element, Class<A> annoType) {
        Assert.notNull(element, Msg.ELEMENT_NOT_NULL);
        Assert.notNull(annoType, Msg.ANNO_TYPE_NOT_NULL);
        A merged = AnnotatedElementUtils.findMergedAnnotation(element, annoType);
        return Optional.ofNullable(merged);
    }
    
    /**
     * Get merged annotation attributes as a Map (Spring-aware).
     */
    public static Map<String, Object> getMergedAnnotationAttributes(AnnotatedElement element, Class<? extends Annotation> annoType) {
        Assert.notNull(element, Msg.ELEMENT_NOT_NULL);
        Assert.notNull(annoType, Msg.ANNO_TYPE_NOT_NULL);
        MergedAnnotations anns = MergedAnnotations.from(element, MergedAnnotations.SearchStrategy.TYPE_HIERARCHY);
        MergedAnnotation<? extends Annotation> ann = anns.get(annoType);
        return ann.isPresent() ? ann.asMap() : Collections.emptyMap();
    }
    
    /**
     * Check if the given object's class has the specified annotation.
     */
    public static boolean hasAnnotation(Object target, Class<? extends Annotation> annoType) {
        Assert.notNull(target, Msg.TARGET_NOT_NULL);
        Assert.notNull(annoType, Msg.ANNO_TYPE_NOT_NULL);
        return hasAnnotation(target.getClass(), annoType);
    }
    
    /**
     * Get merged annotation from object's class, if present.
     */
    public static <A extends Annotation> Optional<A> getMergedAnnotation(Object target, Class<A> annoType) {
        Assert.notNull(target, Msg.TARGET_NOT_NULL);
        Assert.notNull(annoType, Msg.ANNO_TYPE_NOT_NULL);
        return getMergedAnnotation(target.getClass(), annoType);
    }
    
    /**
     * Get merged annotation attributes from object's class, if present.
     */
    public static Map<String, Object> getMergedAnnotationAttributes(Object target, Class<? extends Annotation> annoType) {
        Assert.notNull(target, Msg.TARGET_NOT_NULL);
        Assert.notNull(annoType, Msg.ANNO_TYPE_NOT_NULL);
        return getMergedAnnotationAttributes(target.getClass(), annoType);
    }
    
    /**
     * Find first method annotated with the given annotation (hierarchy-aware).
     */
    public static Optional<Method> findFirstMethodAnnotatedWith(Class<?> type, Class<? extends Annotation> annoType) {
        Assert.notNull(type, Msg.TYPE_NOT_NULL);
        Assert.notNull(annoType, Msg.ANNO_TYPE_NOT_NULL);
        return scanMethods(type, m -> hasAnnotation(m, annoType)).stream().findFirst();
    }
    
    /**
     * Find all methods annotated with the given annotation (hierarchy-aware).
     */
    public static List<Method> findAllMethodsAnnotatedWith(Class<?> type, Class<? extends Annotation> annoType) {
        Assert.notNull(type, Msg.TYPE_NOT_NULL);
        Assert.notNull(annoType, Msg.ANNO_TYPE_NOT_NULL);
        return scanMethods(type, m -> hasAnnotation(m, annoType));
    }
    
    /**
     * Find first field annotated with the given annotation (hierarchy-aware).
     */
    public static Optional<Field> findFirstFieldAnnotatedWith(Class<?> type, Class<? extends Annotation> annoType) {
        Assert.notNull(type, Msg.TYPE_NOT_NULL);
        Assert.notNull(annoType, Msg.ANNO_TYPE_NOT_NULL);
        return scanFields(type, f -> hasAnnotation(f, annoType)).stream().findFirst();
    }
    
    /**
     * Find all fields annotated with the given annotation (hierarchy-aware).
     */
    public static List<Field> findAllFieldsAnnotatedWith(Class<?> type, Class<? extends Annotation> annoType) {
        Assert.notNull(type, Msg.TYPE_NOT_NULL);
        Assert.notNull(annoType, Msg.ANNO_TYPE_NOT_NULL);
        return scanFields(type, f -> hasAnnotation(f, annoType));
    }
    
    // endregion
    
    // region Scanning (Fields/Methods)
    
    /**
     * Scan all fields up the hierarchy (excluding Object), filter by predicate, return as list.
     */
    public static List<Field> scanFields(Class<?> type, Predicate<Field> filter) {
        Assert.notNull(type, Msg.TYPE_NOT_NULL);
        List<Field> result = new ArrayList<>();
        doWithFields(type, f -> {
            if (filter == null || filter.test(f)) {
                result.add(f);
            }
        });
        return result;
    }
    
    /**
     * Scan all methods up the hierarchy (excluding Object), filter by predicate, return as list.
     */
    public static List<Method> scanMethods(Class<?> type, Predicate<Method> filter) {
        Assert.notNull(type, Msg.TYPE_NOT_NULL);
        List<Method> result = new ArrayList<>();
        doWithMethods(type, m -> {
            if (filter == null || filter.test(m)) {
                result.add(m);
            }
        });
        return result;
    }
    
    /**
     * Perform an action for every field (private included) in the class hierarchy.
     */
    public static void doWithFields(Class<?> type, Consumer<Field> action) {
        Assert.notNull(type, Msg.TYPE_NOT_NULL);
        Assert.notNull(action, Msg.ACTION_NOT_NULL);
        org.springframework.util.ReflectionUtils.doWithFields(type, field -> {
            org.springframework.util.ReflectionUtils.makeAccessible(field);
            action.accept(field);
        });
    }
    
    /**
     * Perform an action for every declared method (private included) in the class hierarchy.
     */
    public static void doWithMethods(Class<?> type, Consumer<Method> action) {
        Assert.notNull(type, Msg.TYPE_NOT_NULL);
        Assert.notNull(action, Msg.ACTION_NOT_NULL);
        org.springframework.util.ReflectionUtils.doWithMethods(type, method -> {
            org.springframework.util.ReflectionUtils.makeAccessible(method);
            action.accept(method);
        });
    }
    
    // endregion
    
    // region Generics
    
    /**
     * Resolve generic type argument of a class against a generic super/interface.
     * Example: resolveGenericArg(List<String>, List.class, 0) -> String.class
     */
    public static Optional<Class<?>> resolveGenericArg(Class<?> type, Class<?> genericSuperOrIface, int index) {
        Assert.notNull(type, Msg.TYPE_NOT_NULL);
        Assert.notNull(genericSuperOrIface, Msg.GENERIC_SUPER_NOT_NULL);
        Assert.isTrue(index >= 0, Msg.INDEX_GE_ZERO);
        
        ResolvableType rt = ResolvableType.forClass(type).as(genericSuperOrIface);
        if (rt == ResolvableType.NONE) {
            return Optional.empty();
        }
        ResolvableType arg = rt.getGeneric(index);
        Class<?> clazz = arg.resolve();
        return Optional.ofNullable(clazz);
    }
    
    /**
     * Resolve method return generic type argument at index.
     */
    public static Optional<Class<?>> resolveReturnGenericArg(Method method, int index) {
        Assert.notNull(method, Msg.METHOD_NOT_NULL);
        Assert.isTrue(index >= 0, Msg.INDEX_GE_ZERO);
        
        ResolvableType rt = ResolvableType.forMethodReturnType(method);
        Class<?> c = rt.getGeneric(index).resolve();
        return Optional.ofNullable(c);
    }
    
    /**
     * Resolve field generic type argument at index.
     */
    public static Optional<Class<?>> resolveFieldGenericArg(Field field, int index) {
        Assert.notNull(field, Msg.FIELD_NOT_NULL);
        Assert.isTrue(index >= 0, Msg.INDEX_GE_ZERO);
        
        ResolvableType rt = ResolvableType.forField(field);
        Class<?> c = rt.getGeneric(index).resolve();
        return Optional.ofNullable(c);
    }
    
    // endregion
    
    // region Method Lookup
    
    /**
     * Find a public static method by name and parameter count (searches super types).
     * Throws NoSuchMethodException if not found.
     */
    public static Method findPublicStatic(Class<?> type, String name, int paramCount) throws NoSuchMethodException {
        AtomicReference<Method> found = new AtomicReference<>();
        org.springframework.util.ReflectionUtils
                .doWithMethods(type,
                        m -> found.compareAndSet(null, m),
                        m -> name.equals(m.getName())
                                && Modifier.isPublic(m.getModifiers())
                                && Modifier.isStatic(m.getModifiers())
                                && m.getParameterCount() == paramCount);
        
        Method result = found.get();
        if (result == null) {
            throw new NoSuchMethodException(type.getName() + "#" + name + "(" + paramCount + " params)");
        }
        
        org.springframework.util.ReflectionUtils.makeAccessible(result);
        return result;
    }
    
    /**
     * Find a public instance method by name and parameter count (searches super types).
     * Throws NoSuchMethodException if not found.
     */
    public static Method findPublicInstance(Class<?> type, String name, int paramCount) throws NoSuchMethodException {
        AtomicReference<Method> found = new AtomicReference<>();
        org.springframework.util.ReflectionUtils
                .doWithMethods(type,
                        m -> found.compareAndSet(null, m),
                        m -> name.equals(m.getName())
                                && Modifier.isPublic(m.getModifiers())
                                && !Modifier.isStatic(m.getModifiers())
                                && m.getParameterCount() == paramCount);
        
        Method result = found.get();
        if (result == null) {
            throw new NoSuchMethodException(type.getName() + "#" + name + "(" + paramCount + " params, instance)");
        }
        org.springframework.util.ReflectionUtils.makeAccessible(result);
        return result;
    }
    
    /**
     * Make all given methods accessible (null-safe).
     */
    public static void makeAccessible(Method... methods) {
        if (methods == null)
            return;
        for (Method m : methods) {
            if (m != null) {
                org.springframework.util.ReflectionUtils.makeAccessible(m); // safer than raw setAccessible
            }
        }
    }
    
    // endregion
    
    // region Internals
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Msg {
        static final String TYPE_NOT_NULL = "type must not be null";
        static final String BEAN_NOT_NULL = "bean must not be null";
        static final String PATH_NOT_BLANK = "path must not be blank";
        static final String ELEMENT_NOT_NULL = "element must not be null";
        static final String ANNO_TYPE_NOT_NULL = "annoType must not be null";
        static final String TARGET_NOT_NULL = "target must not be null";
        static final String ACTION_NOT_NULL = "action must not be null";
        static final String METHOD_NOT_NULL = "method must not be null";
        static final String FIELD_NOT_NULL = "field must not be null";
        static final String GENERIC_SUPER_NOT_NULL = "genericSuperOrIface must not be null";
        static final String INDEX_GE_ZERO = "index must be >= 0";
    }
    
    // endregion
}
