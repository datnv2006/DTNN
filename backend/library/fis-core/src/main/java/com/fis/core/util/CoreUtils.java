package com.fis.core.util;

import com.fis.common.util.ClassUtils;
import com.fis.common.util.ReflectionUtils;
import com.fis.core.constants.RequestLoggingConstants;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CoreUtils {
    
    private static final String TENANT_HOLDER = "com.fis.multitenant.context.TenantContextHolder";
    private static final String SECURITY_HOLDER = "org.springframework.security.core.context.SecurityContextHolder";
    private static final String SECURITY_UTILS = "com.fis.security.util.SecurityUtils";
    
    // Tenant cache
    private static volatile Boolean tenantEnabled;
    private static final AtomicReference<TenantMethods> TENANT_METHODS = new AtomicReference<>();
    
    // Security cache
    private static volatile Boolean securityEnabled;
    private static final AtomicReference<SecurityHolderMethods> SECURITY_METHODS = new AtomicReference<>();
    
    // SecurityUtils cache (null = not resolved / fis-security absent)
    private static final AtomicReference<SecurityUtilsMethods> SECURITY_UTILS_METHODS = new AtomicReference<>();
    
    /** Immutable bundle of reflected tenant holder methods, published atomically. */
    private record TenantMethods(Method getId, Method setId, Method clear) {
    }
    
    /** Immutable bundle of reflected SecurityContextHolder methods, published atomically. */
    private record SecurityHolderMethods(Method getContext, Method setContext, Method clearContext) {
    }
    
    /** Immutable bundle of reflected SecurityUtils methods, published atomically. */
    private record SecurityUtilsMethods(Method getUsername, Method getSubject) {
    }
    
    // region Check Availability
    
    /**
     * Checks if multi-tenancy is enabled for the current application.
     *
     * @return true if multi-tenancy is enabled, false otherwise.
     */
    public static boolean isMultiTenantEnabled() {
        ensureTenantCache();
        return Boolean.TRUE.equals(tenantEnabled);
    }
    
    /**
     * Checks if security is enabled for the current application.
     *
     * @return true if security is enabled, false otherwise.
     */
    public static boolean isSecurityEnabled() {
        ensureSecurityCache();
        return Boolean.TRUE.equals(securityEnabled);
    }
    
    // endregion
    
    // region Tenant Helpers
    
    /**
     * Get current tenant id if available.
     */
    public static String getTenantId() {
        // isMultiTenantEnabled() PHẢI chạy trước .get(): nó là chỗ nạp lười cache method phản chiếu.
        TenantMethods tenant = isMultiTenantEnabled() ? TENANT_METHODS.get() : null;
        if (tenant == null || tenant.getId() == null) {
            return null;
        }

        try {
            return invokeStaticString(tenant.getId());
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
            return null;
        }
    }
    
    /**
     * Set current tenant id.
     */
    public static void setTenantId(String tenantId) {
        // isMultiTenantEnabled() PHẢI chạy trước .get(): nó là chỗ nạp lười cache method phản chiếu.
        TenantMethods tenant = isMultiTenantEnabled() ? TENANT_METHODS.get() : null;
        if (tenantId == null || tenant == null || tenant.setId() == null) {
            return;
        }

        try {
            tenant.setId().invoke(null, tenantId);
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
        }
    }
    
    /**
     * Clear tenant context.
     */
    public static void clearTenant() {
        // isMultiTenantEnabled() PHẢI chạy trước .get(): nó là chỗ nạp lười cache method phản chiếu.
        TenantMethods tenant = isMultiTenantEnabled() ? TENANT_METHODS.get() : null;
        if (tenant == null || tenant.clear() == null) {
            return;
        }
        try {
            tenant.clear().invoke(null);
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
        }
    }
    
    // endregion
    
    // region Security Helpers
    
    /**
     * Obtain the security context object if available.
     */
    public static Object getSecurityContext() {
        // isSecurityEnabled() PHẢI chạy trước .get(): nó là chỗ nạp lười cache method phản chiếu.
        SecurityHolderMethods holder = isSecurityEnabled() ? SECURITY_METHODS.get() : null;
        if (holder == null || holder.getContext() == null) {
            return null;
        }
        try {
            return holder.getContext().invoke(null);
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
            return null;
        }
    }
    
    /**
     * Replace the security context.
     */
    public static void setSecurityContext(Object context) {
        // isSecurityEnabled() PHẢI chạy trước .get(): nó là chỗ nạp lười cache method phản chiếu.
        SecurityHolderMethods holder = isSecurityEnabled() ? SECURITY_METHODS.get() : null;
        if (context == null || holder == null || holder.setContext() == null) {
            return;
        }
        try {
            holder.setContext().invoke(null, context);
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
        }
    }
    
    /**
     * Clear security context (no-op if unavailable).
     */
    public static void clearSecurityContext() {
        // isSecurityEnabled() PHẢI chạy trước .get(): nó là chỗ nạp lười cache method phản chiếu.
        SecurityHolderMethods holder = isSecurityEnabled() ? SECURITY_METHODS.get() : null;
        if (holder == null || holder.clearContext() == null) {
            return;
        }
        try {
            holder.clearContext().invoke(null);
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
        }
    }
    
    // endregion
    
    // region Security Utilities
    
    /**
     * Get best-effort username via fis-security SecurityUtils (if present).
     */
    public static String getUsername() {
        ensureSecurityUtilsCache();
        SecurityUtilsMethods utils = SECURITY_UTILS_METHODS.get();
        return utils == null ? null : invokeStaticString(utils.getUsername());
    }
    
    /**
     * Get stable subject identifier via fis-security SecurityUtils (if present).
     */
    public static String getSubject() {
        ensureSecurityUtilsCache();
        SecurityUtilsMethods utils = SECURITY_UTILS_METHODS.get();
        return utils == null ? null : invokeStaticString(utils.getSubject());
    }
    
    // endregion
    
    // region Request Context
    
    /**
     * Return the current request's correlation/request id.
     */
    public static String getRequestId() {
        return HttpUtils.getAttributeAsString(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE);
    }
    
    /**
     * Return the current request's start time in epoch milliseconds.
     *
     * @return epoch millis of request start, or {@code null} if unavailable
     */
    public static Long getRequestStartTimeMs() {
        String startTimeAttr = RequestLoggingConstants.START_TIME_ATTRIBUTE;
        
        // Try stored as Long
        Long asLong = HttpUtils.getAttribute(startTimeAttr, Long.class);
        if (asLong != null) {
            return asLong;
        }
        
        // Try stored as Instant
        Instant asInstant = HttpUtils.getAttribute(startTimeAttr, Instant.class);
        if (asInstant != null) {
            return asInstant.toEpochMilli();
        }
        
        // Try stored as String (numeric)
        String asString = HttpUtils.getAttributeAsString(startTimeAttr);
        if (asString != null) {
            String s = asString.trim();
            if (!s.isEmpty()) {
                try {
                    return Long.parseLong(s);
                } catch (NumberFormatException ignore) {
                    // fall through
                }
            }
        }
        
        return null;
    }
    
    /**
     * Return the current request's start time as {@link Instant}.
     *
     * @return start time instant, or {@code null} if unavailable
     */
    public static Instant getRequestStartTime() {
        Long ms = getRequestStartTimeMs();
        return ms != null ? Instant.ofEpochMilli(ms) : null;
    }
    
    // endregion
    
    // region Private Methods
    
    private static void ensureTenantCache() {
        if (tenantEnabled != null) {
            return;
        }
        
        synchronized (CoreUtils.class) {
            if (tenantEnabled != null) {
                return;
            }
            
            if (!ClassUtils.exists(TENANT_HOLDER)) {
                tenantEnabled = false;
                return;
            }
            
            try {
                Class<?> holderClass = ClassUtils.load(TENANT_HOLDER);
                Method getId = ReflectionUtils.findPublicStatic(holderClass, "getTenantId", 0);
                Method setId = ReflectionUtils.findPublicStatic(holderClass, "setTenantId", 1);
                Method clear = ReflectionUtils.findPublicStatic(holderClass, "clear", 0);

                ReflectionUtils.makeAccessible(getId, setId, clear);
                TENANT_METHODS.set(new TenantMethods(getId, setId, clear));
                tenantEnabled = true;
            } catch (Exception ex) {
                tenantEnabled = false;
            }
        }
    }
    
    private static void ensureSecurityCache() {
        if (securityEnabled != null) {
            return;
        }
        
        synchronized (CoreUtils.class) {
            if (securityEnabled != null) {
                return;
            }
            
            if (!ClassUtils.exists(SECURITY_HOLDER)) {
                securityEnabled = false;
                return;
            }
            
            try {
                Class<?> holderClass = ClassUtils.load(SECURITY_HOLDER);

                Method getContext = ReflectionUtils.findPublicStatic(holderClass, "getContext", 0);
                Method setContext = ReflectionUtils.findPublicStatic(holderClass, "setContext", 1);
                Method clearContext = ReflectionUtils.findPublicStatic(holderClass, "clearContext", 0);

                ReflectionUtils.makeAccessible(getContext, setContext, clearContext);
                SECURITY_METHODS.set(new SecurityHolderMethods(getContext, setContext, clearContext));
                securityEnabled = true;
            } catch (Exception ex) {
                securityEnabled = false;
            }
        }
    }
    
    private static void ensureSecurityUtilsCache() {
        if (SECURITY_UTILS_METHODS.get() != null) {
            return;
        }

        synchronized (CoreUtils.class) {
            if (SECURITY_UTILS_METHODS.get() != null) {
                return;
            }
            
            if (!ClassUtils.exists(SECURITY_UTILS)) {
                return; // fis-security not on classpath -> keep nulls
            }
            
            try {
                Class<?> utilsClass = ClassUtils.load(SECURITY_UTILS);
                Method getUsername = ReflectionUtils.findPublicStatic(utilsClass, "getUsername", 0);
                Method getSubject = ReflectionUtils.findPublicStatic(utilsClass, "getSubject", 0);
                ReflectionUtils.makeAccessible(getUsername, getSubject);
                SECURITY_UTILS_METHODS.set(new SecurityUtilsMethods(getUsername, getSubject));
            } catch (Exception ex) {
                SECURITY_UTILS_METHODS.set(null);
            }
        }
    }
    
    /**
     * Invoke a static no-arg method and return string value.
     */
    private static String invokeStaticString(Method m) {
        if (m == null) {
            return null;
        }
        try {
            Object v = m.invoke(null);
            return Objects.toString(v, null);
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
            return null;
        }
    }
    
    // endregion Private Methods
}
