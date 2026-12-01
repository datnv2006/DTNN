package com.fis.core.util;

import com.fis.common.util.ClassUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.*;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.env.Environment;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

import java.lang.reflect.Constructor;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * @author Phuc Vu Minh
 * @since 15/08/2025
 */
@Component
@Lazy(false)
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ApplicationContextUtils implements ApplicationContextAware, DisposableBean, ApplicationEventPublisherAware {
    
    private static ConfigurableApplicationContext ctx;
    private static DefaultListableBeanFactory beanFactory;
    private static ApplicationEventPublisher publisher;
    
    // region Lifecycle Wiring
    
    @Override
    public void setApplicationContext(@NonNull ApplicationContext applicationContext) throws BeansException {
        ConfigurableApplicationContext cac = (ConfigurableApplicationContext) applicationContext;
        setContext(cac);
    }
    
    @Override
    public void setApplicationEventPublisher(@NonNull ApplicationEventPublisher applicationEventPublisher) {
        setPublisher(applicationEventPublisher);
    }
    
    @Override
    public void destroy() {
        clearStatics();
    }
    
    // endregion
    
    // region Core Getters
    
    /**
     * Get the current ConfigurableApplicationContext.
     */
    public static ConfigurableApplicationContext context() {
        requireReady();
        return ctx;
    }
    
    /**
     * Get a bean by name.
     */
    public static Object getBean(String name) {
        requireReady();
        return ctx.getBean(name);
    }
    
    /**
     * Get a bean by type.
     */
    public static <T> T getBean(Class<T> type) {
        requireReady();
        return ctx.getBean(type);
    }
    
    /**
     * Get a bean by full class name.
     */
    @SuppressWarnings("unchecked")
    public static <T> T getBeanByClassName(String className) {
        requireReady();
        Class<?> type = ClassUtils.load(className);
        return (T) ctx.getBean(type);
    }
    
    /**
     * Get a bean by name and type.
     */
    public static <T> T getBean(String name, Class<T> type) {
        requireReady();
        return ctx.getBean(name, type);
    }
    
    /**
     * Get lazy/optional access to a bean provider.
     */
    public static <T> ObjectProvider<T> getProvider(Class<T> type) {
        requireReady();
        return ctx.getBeanProvider(type);
    }
    
    /**
     * Try to get a bean if present, otherwise return Optional.empty().
     */
    public static <T> Optional<T> getIfAvailable(Class<T> type) {
        requireReady();
        ObjectProvider<T> p = ctx.getBeanProvider(type);
        return Optional.ofNullable(p.getIfAvailable());
    }
    
    /**
     * Get all beans of a given type as a map (beanName -> bean).
     */
    public static <T> Map<String, T> getBeansOfType(Class<T> type) {
        requireReady();
        return ctx.getBeansOfType(type);
    }
    
    /**
     * Get all bean names for a given type.
     */
    public static String[] getBeanNamesForType(Class<?> type) {
        requireReady();
        return ctx.getBeanNamesForType(type);
    }
    
    /**
     * Get a bean by type from the Spring context.
     * If absent, create a new instance via no-arg constructor.
     * <p>
     * NOTE: The newly created instance is NOT registered as a Spring bean.
     */
    public static <T> T getOrNew(Class<T> type) {
        requireReady();
        Assert.notNull(type, Msg.BEAN_TYPE_NULL);
        
        // Try from context
        Optional<T> bean = getIfAvailable(type);
        if (bean.isPresent()) {
            return bean.get();
        }
        
        // Fallback: new instance
        try {
            Constructor<T> ctor = type.getDeclaredConstructor();
            return ctor.newInstance();
        } catch (NoSuchMethodException e) {
            throw new IllegalArgumentException(
                    "Type " + type.getName() + " must have a no-arg constructor", e
            );
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to instantiate " + type.getName(), e);
        }
    }
    
    // endregion
    
    // region Existence & Metadata
    
    /**
     * Check if a bean with given name exists.
     */
    public static boolean containsBean(String name) {
        requireReady();
        return ctx.containsBean(name);
    }
    
    /**
     * Check if any bean of the given type exists in the context.
     */
    public static boolean containsBean(Class<?> type) {
        requireReady();
        Assert.notNull(type, Msg.BEAN_TYPE_NULL);
        return ctx.getBeanNamesForType(type).length > 0;
    }
    
    /**
     * Check if a bean definition with given name exists (not only singleton instance).
     */
    public static boolean containsBeanDefinition(String name) {
        requireReady();
        return beanFactory.containsBeanDefinition(name);
    }
    
    /**
     * Determine if the named bean is a singleton.
     */
    public static boolean isSingleton(String name) {
        requireReady();
        return ctx.isSingleton(name);
    }
    
    /**
     * Determine if the named bean is a prototype.
     */
    public static boolean isPrototype(String name) {
        requireReady();
        return ctx.isPrototype(name);
    }
    
    /**
     * Get the bean type by name (may be null if not resolvable).
     */
    public static Class<?> getType(String name) {
        requireReady();
        return ctx.getType(name);
    }
    
    // endregion
    
    // region Register / Remove
    
    /**
     * Register a ready-made singleton instance under the given name.
     * Dependencies on this bean will be injected and lifecycle callbacks invoked.
     *
     * @throws IllegalStateException if the name already exists.
     */
    public static synchronized void registerSingleton(String name, Object instance) {
        requireReady();
        Assert.hasText(name, Msg.BEAN_NAME_EMPTY);
        Assert.notNull(instance, Msg.BEAN_INSTANCE_NULL);
        if (ctx.containsBean(name) || beanFactory.containsBeanDefinition(name)) {
            throw new IllegalStateException(Msg.BEAN_EXISTS + name);
        }
        
        // Inject any @Autowired fields into the instance
        beanFactory.autowireBean(instance);
        
        // Run init callbacks (@PostConstruct, InitializingBean, etc.)
        Object initialized = beanFactory.initializeBean(instance, name);
        
        // Register the initialized instance as a singleton
        beanFactory.registerSingleton(name, initialized);
    }
    
    /**
     * Register a bean by class with an optional customizer for the BeanDefinition.
     * This creates a new definition and lets the container manage its lifecycle.
     */
    public static synchronized <T> void registerBeanDefinition(String name, Class<T> beanClass, Consumer<RootBeanDefinition> customizer) {
        requireReady();
        Assert.hasText(name, Msg.BEAN_NAME_EMPTY);
        Assert.notNull(beanClass, Msg.BEAN_CLASS_NULL);
        
        if (ctx.containsBean(name) || beanFactory.containsBeanDefinition(name)) {
            throw new IllegalStateException(Msg.BEAN_EXISTS + name);
        }
        
        RootBeanDefinition def = new RootBeanDefinition(beanClass);
        if (customizer != null) {
            customizer.accept(def);
        }
        
        beanFactory.registerBeanDefinition(name, def);
    }
    
    /**
     * Convenience overload to register a bean with a Supplier (factory method).
     * Useful when construction needs arguments or custom logic.
     */
    public static synchronized <T> void registerBeanWithSupplier(String name, Class<T> beanClass, Supplier<T> supplier) {
        registerBeanDefinition(name, beanClass, def -> def.setInstanceSupplier(supplier));
    }
    
    /**
     * Remove a bean by name: destroys singleton instance (if any)
     * and removes its BeanDefinition (if present).
     */
    public static synchronized void removeBean(String name) {
        requireReady();
        Assert.hasText(name, Msg.BEAN_NAME_EMPTY);
        
        // Destroy singleton instance (if present)
        if (beanFactory.containsSingleton(name)) {
            // DefaultListableBeanFactory exposes destroySingleton publicly
            beanFactory.destroySingleton(name);
        }
        
        // Remove definition (if present)
        if (beanFactory.containsBeanDefinition(name)) {
            beanFactory.removeBeanDefinition(name);
        }
    }
    
    /**
     * Replace an existing bean by removing it then registering a new singleton instance.
     */
    public static synchronized void replaceSingleton(String name, Object newInstance) {
        removeBean(name);
        registerSingleton(name, newInstance);
    }
    
    /**
     * Register a bean with the given name if it doesn't already exist.
     *
     * @param beanName bean name
     * @param type     bean type (erased)
     * @param supplier instance supplier
     * @param <T>      type param
     */
    public static <T> void registerIfAbsent(String beanName, Class<T> type, Supplier<T> supplier) {
        boolean exists = containsBean(beanName) || containsBeanDefinition(beanName);
        if (!exists) {
            registerBeanWithSupplier(beanName, type, supplier);
        }
    }
    
    // endregion
    
    // region Autowire / Init External Object
    
    /**
     * Autowire dependencies into an existing object that is not managed by Spring.
     * Does NOT register it as a bean.
     */
    public static void autowire(Object target) {
        requireReady();
        Assert.notNull(target, "Target must not be null");
        beanFactory.autowireBean(target);
    }
    
    /**
     * Autowire + initialize lifecycle callbacks on an external object (not registered).
     */
    public static <T> T autowireAndInitialize(T target, String tempName) {
        autowire(target);
        
        @SuppressWarnings("unchecked")
        T initialized = (T) beanFactory.initializeBean(target, tempName);
        return initialized;
    }
    
    // endregion
    
    // region Environment / Messages / Events
    
    /**
     * Get Spring Environment.
     */
    public static Environment env() {
        requireReady();
        return ctx.getEnvironment();
    }
    
    /**
     * Get a property with optional target type, returning Optional.empty() if missing.
     */
    public static <T> Optional<T> getProperty(String key, Class<T> type) {
        requireReady();
        Assert.hasText(key, "Property key must not be empty");
        T value = env().getProperty(key, type);
        return Optional.ofNullable(value);
    }
    
    /**
     * Resolve placeholders like "${...}" using Environment.
     */
    public static String resolvePlaceholders(String text) {
        requireReady();
        return env().resolvePlaceholders(text);
    }
    
    /**
     * Get a localized message from MessageSource (delegates to ApplicationContext).
     */
    public static String getMessage(String code, Object[] args, String defaultMessage, Locale locale) {
        requireReady();
        return ctx.getMessage(code, args, defaultMessage, locale);
    }
    
    /**
     * Publish an application event.
     */
    public static void publishEvent(Object event) {
        requireReady();
        Assert.notNull(event, "Event must not be null");
        publisher.publishEvent(event);
    }
    
    // endregion
    
    // region Internals
    
    private static void requireReady() {
        Assert.notNull(ctx, "ApplicationContext not initialized yet");
        Assert.notNull(beanFactory, "BeanFactory not initialized yet");
        Assert.notNull(publisher, "EventPublisher not initialized yet");
    }
    
    /**
     * Set context & beanFactory atomically.
     */
    private static void setContext(ConfigurableApplicationContext cac) {
        ctx = cac;
        beanFactory = (DefaultListableBeanFactory) cac.getBeanFactory();
    }
    
    /**
     * Set event publisher.
     */
    private static void setPublisher(ApplicationEventPublisher p) {
        publisher = p;
    }
    
    /**
     * Clear all static references on shutdown.
     */
    private static void clearStatics() {
        publisher = null;
        beanFactory = null;
        ctx = null;
    }
    
    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    private static final class Msg {
        static final String BEAN_NAME_EMPTY = "Bean name must not be empty";
        static final String BEAN_TYPE_NULL = "Bean type must not be null";
        static final String BEAN_CLASS_NULL = "Bean class must not be null";
        static final String BEAN_INSTANCE_NULL = "Bean instance must not be null";
        static final String BEAN_EXISTS = "Bean name already exists: ";
    }
    
    // endregion
}
