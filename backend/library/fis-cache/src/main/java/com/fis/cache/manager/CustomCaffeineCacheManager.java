package com.fis.cache.manager;

import com.fis.cache.config.properties.CacheProperties;
import com.fis.core.util.CoreUtils;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.CaffeineSpec;
import lombok.NonNull;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.cache.Cache;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Locale;
import java.util.Objects;

/**
 * Caffeine CacheManager that enables dynamic TTL via cache name suffix, e.g. "users#15m".
 * <p>
 * Behavior:
 * <ul>
 *   <li>With TTL suffix (e.g., "name#15m"): start from spec (if any) then enforce expireAfterWrite=parsed TTL.
 *       Other spec rules (maximumSize, weakKeys, expireAfterAccess, recordStats, ...) remain intact.</li>
 *   <li>Without TTL suffix: use spec as-is. If spec is absent, fall back to InMem defaults
 *       (maximumSize, expireAfterWrite/access, weakKeys, weakValues, recordStats).</li>
 * </ul>
 * <p>
 * Notes:
 * <ul>
 *   <li>Do NOT call {@code setCacheSpecification} or {@code setCaffeine} on the manager.
 *       We build a per-cache Caffeine builder to support dynamic TTL safely.</li>
 *   <li>Allow-null-values is taken from properties.</li>
 * </ul>
 *
 * @author Phuc Vu Minh
 * @since 26/08/2025
 */
public class CustomCaffeineCacheManager extends CaffeineCacheManager {
    
    /**
     * Suffix separator between cache name and TTL, e.g. "users#15m".
     */
    public static final String TTL_SUFFIX_SEPARATOR = "#";
    
    private final CacheProperties.InMem props;
    private final String baseSpecText;
    private final CaffeineSpec baseSpec;
    
    private boolean useKeyPrefix = true;
    private String keyPrefix;
    private String keySeparator = "";
    
    public CustomCaffeineCacheManager(CacheProperties.InMem props) {
        this.props = Objects.requireNonNull(props, "props");
        
        setAllowNullValues(props.isCacheNullValues());
        
        this.baseSpecText = StringUtils.hasText(props.getSpec()) ? props.getSpec() : null;
        this.baseSpec = (StringUtils.hasText(props.getSpec()))
                ? CaffeineSpec.parse(props.getSpec())
                : null;
    }
    
    @NonNull
    @Override
    protected Cache createCaffeineCache(@NonNull String name) {
        // Build base from spec (if any) or from defaults
        Caffeine<@NonNull Object, @NonNull Object> builder = (baseSpec != null)
                ? Caffeine.from(baseSpec)
                : baseBuilderFromDefaults();
        
        // Apply TTL rules
        Duration ttl = extractTtlSuffix(name);
        if (ttl != null && !ttl.isNegative()) {
            if (!ttl.isZero()) {
                builder = applyExpireAfterWriteSafely(builder, ttl);
            }
        } else if (baseSpec == null) {
            // No TTL suffix & no spec -> apply default durations if provided
            if (props.getExpireAfterWrite() != null) {
                builder.expireAfterWrite(props.getExpireAfterWrite());
            }
            if (props.getExpireAfterAccess() != null) {
                builder.expireAfterAccess(props.getExpireAfterAccess());
            }
        }
        
        return new CaffeineCache(name, builder.build(), isAllowNullValues());
    }
    
    @Override
    public Cache getCache(@NonNull String name) {
        String resolved = resolveTenantAwareName(name);
        return super.getCache(resolved);
    }
    
    public void setKeyPrefixing(boolean useKeyPrefix, String keyPrefix, String keySeparator) {
        this.useKeyPrefix = useKeyPrefix;
        this.keyPrefix = keyPrefix;
        if (StringUtils.hasText(keySeparator)) {
            this.keySeparator = keySeparator;
        }
    }
    
    // region Helpers
    
    /**
     * Build a base builder from property defaults (used when spec is absent).
     */
    private Caffeine<@NonNull Object, @NonNull Object> baseBuilderFromDefaults() {
        Caffeine<@NonNull Object, @NonNull Object> b = Caffeine.newBuilder();
        
        if (props.getMaximumSize() != null) {
            b.maximumSize(props.getMaximumSize());
        }
        if (props.isWeakKeys()) {
            b.weakKeys();
        }
        if (props.isWeakValues()) {
            b.weakValues();
        }
        if (props.isRecordStats()) {
            b.recordStats();
        }
        
        return b;
    }
    
    /**
     * Extract TTL from cache name suffix using Spring Boot's DurationStyle.
     * Examples: "15m", "2h", "30s", "1d", "PT15M".
     * Returns null if suffix missing or invalid.
     */
    private Duration extractTtlSuffix(String name) {
        if (!props.isCacheableDynamicTtlEnabled()) {
            return null;
        }
        
        int idx = name.lastIndexOf(TTL_SUFFIX_SEPARATOR);
        if (idx < 0 || idx == name.length() - 1) {
            return null;
        }
        
        String raw = name.substring(idx + 1);
        try {
            return DurationStyle.detectAndParse(raw);
        } catch (IllegalArgumentException ignored) {
            return null; // invalid suffix -> fall back to defaults
        }
    }
    
    /**
     * Build a tenant-aware cache name.
     * <p>
     * Format:
     * <pre>
     * {tenant}{sep}{optionalKeyPrefix}{sep}{originalName}
     * </pre>
     *
     * <p>Examples:</p>
     * <ul>
     *   <li>tenant="evn01", keyPrefix="app", name="users#15m"
     *       → {@code "evn01::app::users#15m"}</li>
     *   <li>tenant empty/null
     *       → {@code "default::users#15m"}</li>
     * </ul>
     *
     * <p>If multi-tenant is disabled, only the optional keyPrefix (if any) is applied.</p>
     */
    private String resolveTenantAwareName(String originalName) {
        String optPrefix = (useKeyPrefix && StringUtils.hasText(keyPrefix))
                ? (keyPrefix + keySeparator)
                : "";
        
        if (CoreUtils.isMultiTenantEnabled()) {
            String tenant = CoreUtils.getTenantId();
            String tenantPart = (StringUtils.hasText(tenant) ? tenant : "default") + keySeparator;
            return tenantPart + optPrefix + originalName;
        }
        
        // Single-tenant: keep original, but still allow optional keyPrefix for parity with Redis.
        return optPrefix.isEmpty() ? originalName : (optPrefix + originalName);
    }
    
    /**
     * Safely apply expireAfterWrite on a builder.
     * If the base spec already declared expireAfterWrite, rebuild a fresh builder
     * with that token removed, then apply the provided TTL while preserving other options.
     *
     * @param builder Current Caffeine builder
     * @param ttl     Desired TTL to apply
     * @return Builder that has expireAfterWrite(ttl) applied without conflicts
     */
    private Caffeine<@NonNull Object, @NonNull Object> applyExpireAfterWriteSafely(
            Caffeine<@NonNull Object, @NonNull Object> builder, Duration ttl) {
        try {
            return builder.expireAfterWrite(ttl);
        } catch (IllegalStateException ex) {
            Caffeine<@NonNull Object, @NonNull Object> fallback =
                    (baseSpecText != null) ? buildFromSpecWithoutEAW(baseSpecText) : baseBuilderFromDefaults();
            return fallback.expireAfterWrite(ttl);
        }
    }
    
    /**
     * Build a Caffeine builder from a spec string with expireAfterWrite removed.
     * Keeps all other tokens intact (maximumSize, weakKeys, recordStats, ...).
     */
    private Caffeine<@NonNull Object, @NonNull Object> buildFromSpecWithoutEAW(String specText) {
        String cleaned = stripExpireAfterWrite(specText);
        return StringUtils.hasText(cleaned)
                ? Caffeine.from(CaffeineSpec.parse(cleaned))
                : baseBuilderFromDefaults();
    }
    
    /**
     * Remove the "expireAfterWrite=..." token from a Caffeine spec string (case-insensitive),
     * preserving other options.
     */
    private static String stripExpireAfterWrite(String spec) {
        if (!StringUtils.hasText(spec)) {
            return spec;
        }
        
        String[] parts = spec.split(",");
        StringBuilder sb = new StringBuilder();
        
        for (String part : parts) {
            String token = part.trim();
            if (!token.isEmpty()) {
                // Keep only tokens that do NOT start with "expireAfterWrite" (case-insensitive)
                String lower = token.toLowerCase(Locale.ROOT);
                if (!lower.startsWith("expireafterwrite")) {
                    if (!sb.isEmpty()) {
                        sb.append(',');
                    }
                    sb.append(token);
                }
            }
        }
        
        return sb.toString();
    }
    
    // endregion
}
