package com.fis.core.util;

import com.fis.core.factory.MapEntryFactoryBean;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.context.properties.bind.BindResult;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.*;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Utility methods for working with Spring {@link BeanDefinitionRegistry}.
 * Provides helper methods to dynamically register bean definitions.
 *
 * @author Phuc Vu Minh
 * @since 18/09/2025
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BeanDefinitionUtils {
    
    /**
     * Register a {@link MapEntryFactoryBean} definition that exposes a single entry from a target Map bean.
     *
     * @param registry       the {@link BeanDefinitionRegistry}
     * @param targetBeanName the name for the new bean definition
     * @param mapBeanName    the name of the Map bean holding entries
     * @param delimiter      the delimiter used to extract the entry key from {@code targetBeanName}
     * @param requiredType   the required type of the Map entry value
     */
    public static void registerMapEntry(BeanDefinitionRegistry registry,
                                        String targetBeanName,
                                        String mapBeanName,
                                        String delimiter,
                                        Class<?> requiredType) {
        if (registry.containsBeanDefinition(targetBeanName) || registry.isBeanNameInUse(targetBeanName)) {
            return;
        }
        BeanDefinitionBuilder bdb = BeanDefinitionBuilder.genericBeanDefinition(MapEntryFactoryBean.class);
        bdb.addPropertyValue("mapBeanName", mapBeanName);
        bdb.addPropertyValue("requiredType", requiredType);
        
        // Extract key using provided delimiter
        String id;
        int idx = targetBeanName.lastIndexOf(delimiter);
        if (idx != -1) {
            id = targetBeanName.substring(idx + delimiter.length());
        } else {
            id = targetBeanName;
        }
        bdb.addPropertyValue("key", id);
        
        AbstractBeanDefinition bd = bdb.getBeanDefinition();
        bd.setRole(BeanDefinition.ROLE_INFRASTRUCTURE);
        bd.setAutowireCandidate(true);
        
        registry.registerBeanDefinition(targetBeanName, bd);
    }
    
    /**
     * Detect IDs from the given {@link Environment}, under a prefix like {@code "messaging.kafka."}.
     * Accepts all non-empty IDs by default.
     *
     * @param environment the Spring {@link Environment}
     * @param prefix      the prefix ending with a dot, e.g. {@code "messaging.kafka."}
     * @return ordered set of discovered IDs (never {@code null})
     * @throws IllegalArgumentException if environment cannot expose {@link PropertySources}
     */
    public static Set<String> detectIdsByPropertySources(Environment environment, String prefix) {
        return detectIdsByPropertySources(environment, prefix, BeanDefinitionUtils::defaultIdAccept);
    }
    
    /**
     * Detect IDs from the given {@link Environment}, under a prefix like {@code "messaging.kafka."}.
     *
     * @param environment the Spring {@link Environment}
     * @param prefix      the prefix ending with a dot, e.g. {@code "messaging.kafka."}
     * @param idFilter    optional filter to decide whether an extracted ID is a candidate
     * @return ordered set of discovered IDs (never {@code null})
     * @throws IllegalArgumentException if environment cannot expose {@link PropertySources}
     */
    public static Set<String> detectIdsByPropertySources(Environment environment,
                                               String prefix,
                                               Predicate<String> idFilter) {
        Objects.requireNonNull(environment, "environment must not be null");
        PropertySources sources = resolvePropertySources(environment);
        return detectIdsByPropertySources(sources, prefix, idFilter);
    }
    
    /**
     * Detect IDs from a {@link PropertySources} collection under a prefix like {@code "messaging.kafka."}.
     * Use this overload if you already have {@link PropertySources}.
     *
     * @param propertySources property sources to scan
     * @param prefix          the prefix ending with a dot, e.g. {@code "messaging.kafka."}
     * @param idFilter        optional filter to decide whether an extracted ID is a candidate
     * @return ordered set of discovered IDs (never {@code null})
     */
    public static Set<String> detectIdsByPropertySources(PropertySources propertySources,
                                               String prefix,
                                               Predicate<String> idFilter) {
        Objects.requireNonNull(propertySources, "propertySources must not be null");
        Objects.requireNonNull(prefix, "prefix must not be null");
        if (!prefix.endsWith(".")) {
            throw new IllegalArgumentException("prefix must end with '.' (e.g. 'messaging.kafka.')");
        }
        Predicate<String> filter = (idFilter != null) ? idFilter : BeanDefinitionUtils::defaultIdAccept;
        
        Set<String> ids = new LinkedHashSet<>();
        for (PropertySource<?> ps : propertySources) {
            if (ps instanceof EnumerablePropertySource<?> eps) {
                extractIdsFromPropertySource(eps, prefix, filter, ids);
            }
        }
        return ids;
    }
    
    /**
     * Detect IDs by binding a map under the given prefix and returning its key set.
     * Example: prefix "messaging.kafka" -> keys of that map are IDs.
     *
     * @param environment Spring environment
     * @param mapPrefix   e.g. "messaging.kafka"
     * @return ordered set of discovered IDs
     */
    public static Set<String> detectIdsByBinder(Environment environment, String mapPrefix) {
        Objects.requireNonNull(environment, "environment must not be null");
        Objects.requireNonNull(mapPrefix, "mapPrefix must not be null");
        Set<String> ids = new LinkedHashSet<>();
        try {
            Binder binder = Binder.get(environment);
            BindResult<Map<String, Object>> result = binder.bind(mapPrefix, Bindable.mapOf(String.class, Object.class));
            if (result.isBound()) {
                ids.addAll(result.get().keySet());
            }
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
        }
        return ids;
    }
    
    /**
     * Discover section IDs under a map prefix (e.g., "messaging.kafka"),
     * preferring Spring Boot Binder for robustness; falls back to PropertySources scan.
     */
    public static Set<String> detectIdsPreferred(Environment env,
                                                 String mapPrefix,
                                                 Predicate<String> idFilter) {
        // Prefer Binder: robust across YAML/Properties/ENV (Docker/K8s), respects precedence
        Set<String> ids = detectIdsByBinder(env, mapPrefix);
        if (!ids.isEmpty()) {
            return filterIds(ids, idFilter);
        }
        
        // Fallback: scan property names; normalize ENV keys so it also works in Docker/K8s
        String dottedPrefix = mapPrefix.endsWith(".") ? mapPrefix : mapPrefix + ".";
        return detectIdsByPropertySources(env, dottedPrefix, idFilter);
    }
    
    
    // region Helpers
    
    private static Set<String> filterIds(Set<String> source, Predicate<String> idFilter) {
        if (idFilter == null) {
            return source;
        }
        Set<String> out = new LinkedHashSet<>();
        for (String id : source) {
            if (idFilter.test(id)) {
                out.add(id);
            }
        }
        return out;
    }
    
    private static void extractIdsFromPropertySource(EnumerablePropertySource<?> eps,
                                                     String prefix,
                                                     Predicate<String> filter,
                                                     Set<String> ids) {
        for (String name : eps.getPropertyNames()) {
            if (name != null && name.startsWith(prefix)) {
                String id = extractIdFromName(name, prefix);
                if (id != null && filter.test(id)) {
                    ids.add(id);
                }
            }
        }
    }
    
    private static String extractIdFromName(String name, String prefix) {
        String rest = name.substring(prefix.length()); // "<id>...."
        int dot = rest.indexOf('.');
        if (dot > 0) {
            return rest.substring(0, dot);
        }
        return null;
    }
    
    private static boolean defaultIdAccept(String id) {
        if (id == null) {
            return false;
        }
        String trimmed = id.trim();
        return !trimmed.isEmpty();
    }
    
    private static PropertySources resolvePropertySources(Environment environment) {
        if (environment instanceof ConfigurableEnvironment configurable) {
            return configurable.getPropertySources();
        }
        // Fail fast with clear message (avoids brittle casts to AbstractEnvironment).
        throw new IllegalArgumentException(
                "Environment does not expose PropertySources. " +
                        "Pass a ConfigurableEnvironment or use the overload accepting PropertySources.");
    }
    
    // endregion
}
