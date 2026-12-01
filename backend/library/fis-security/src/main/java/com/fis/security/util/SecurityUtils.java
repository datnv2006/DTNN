package com.fis.security.util;

import com.fis.security.constants.JwtTokenConstants;
import com.fis.security.constants.SecurityConstants;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.net.URI;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * @author Phuc Vu Minh
 * @since 21/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SecurityUtils {
    
    /** Đoạn cố định trong issuer Keycloak {@code https://host/realms/{realm}} — không phải địa chỉ triển khai. */
    private static final String REALM_MARKER = "/realms/";
    
    // region Core Accessors (Existing)
    
    /**
     * Get current Jwt from SecurityContext, or null.
     */
    public static Jwt getJwt() {
        Authentication auth = getAuthentication();
        return (auth instanceof JwtAuthenticationToken jat) ? jat.getToken() : null;
    }
    
    /**
     * Get raw token string, or null.
     */
    public static String getTokenString() {
        Jwt jwt = getJwt();
        return jwt == null ? null : jwt.getTokenValue();
    }
    
    /**
     * Get issuer (iss), or null.
     */
    public static String getIssuer() {
        Jwt jwt = getJwt();
        return jwt == null ? null : String.valueOf(jwt.getIssuer());
    }
    
    /**
     * Extract realm from issuer in form: <a href="https://host/realms/{realm}">https://host/realms/{realm}</a>{realm}.
     */
    public static String getRealm() {
        String iss = getIssuer();
        if (iss == null) {
            return null;
        }
        
        int idx = iss.lastIndexOf(REALM_MARKER);
        return idx >= 0 ? iss.substring(idx + REALM_MARKER.length()) : null;
    }
    
    /**
     * Get preferred_username.
     */
    public static String getUsername() {
        String username = getUsernameFromJwt();
        return username == null ? getUsernameFromBasic() : username;
    }

    /**
     * Get name.
     */
    public static String getName() {
        String name = getNameFromJwt();
        return name == null ? null : name;
    }
    /**
     * Get subject.
     */
    public static String getSubject() {
        Jwt jwt = getJwt();
        return jwt == null ? null : jwt.getSubject();
    }
    
    /**
     * Get email claim.
     */
    public static String getEmail() {
        Jwt jwt = getJwt();
        return jwt == null ? null : jwt.getClaimAsString(JwtTokenConstants.Claim.EMAIL);
    }
    
    /**
     * Get otherClaims-like map (realm_access, resource_access, etc.).
     */
    public static Map<String, Object> getClaims() {
        Jwt jwt = getJwt();
        return jwt == null ? null : jwt.getClaims();
    }
    
    // endregion
    
    // region Authentication Helpers
    
    /**
     * Get current Authentication, or null.
     */
    public static Authentication getAuthentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }
    
    /**
     * True if current user is authenticated (not anonymous).
     */
    public static boolean isAuthenticated() {
        Authentication auth = getAuthentication();
        return auth != null
                && auth.isAuthenticated()
                && !(auth instanceof AnonymousAuthenticationToken);
    }
    
    /**
     * Get current authorities as an immutable Set of strings.
     */
    public static Set<String> getAuthorities() {
        Authentication auth = getAuthentication();
        if (auth == null) {
            return Collections.emptySet();
        }
        
        return auth.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toUnmodifiableSet());
    }
    
    // endregion
    
    // region Authority / Role Checks
    
    /**
     * Check if current Authentication has a specific authority.
     */
    public static boolean hasAuthority(@NonNull String authority) {
        return getAuthorities().contains(authority);
    }
    
    /**
     * Check if current Authentication has any of the given authorities.
     */
    public static boolean hasAnyAuthority(@NonNull String... authorities) {
        if (authorities.length == 0) {
            return false;
        }
        
        Set<String> current = getAuthorities();
        for (String a : authorities) {
            if (current.contains(a)) {
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * Check role by converting to authority with ROLE_ prefix if missing.
     */
    public static boolean hasRole(@NonNull String role) {
        return hasAuthority(normalizeRole(role));
    }
    
    /**
     * Check if user has any of roles (auto-prefix ROLE_ if missing).
     */
    public static boolean hasAnyRole(@NonNull String... roles) {
        if (roles.length == 0) {
            return false;
        }
        
        String[] normalized = Arrays.stream(roles).map(SecurityUtils::normalizeRole).toArray(String[]::new);
        return hasAnyAuthority(normalized);
    }
    
    private static String normalizeRole(String role) {
        return role.startsWith(SecurityConstants.ROLE_PREFIX) ? role : SecurityConstants.ROLE_PREFIX + role;
    }
    
    // endregion
    
    // region Generic Claim Helpers
    
    /**
     * Get claim (typed), or null.
     */
    @SuppressWarnings("unchecked")
    public static <T> T getClaim(String name, Class<T> type) {
        Jwt jwt = getJwt();
        if (jwt == null) {
            return null;
            
        }
        
        Object v = jwt.getClaim(name);
        if (v == null) {
            return null;
        }
        
        if (type.isInstance(v)) {
            return type.cast(v);
        }
        
        // Attempt to coerce common primitives
        if (type == String.class) {
            return (T) String.valueOf(v);
        }
        
        return null;
    }
    
    /**
     * Get claim as String, or defaultVal if absent.
     */
    public static String getClaimAsString(String name, String defaultVal) {
        String v = getClaim(name, String.class);
        return v != null ? v : defaultVal;
    }
    
    /**
     * Get claim as List&lt;String&gt; supporting both array and space-delimited string.
     */
    public static List<String> getClaimAsStringList(String name) {
        Jwt jwt = getJwt();
        if (jwt == null) {
            return Collections.emptyList();
        }
        
        Object v = jwt.getClaim(name);
        if (v == null) {
            return Collections.emptyList();
        }
        
        if (v instanceof Collection<?> c) {
            return c.stream().map(String::valueOf).toList();
        }
        
        if (v instanceof String s) {
            if (s.isBlank()) {
                return Collections.emptyList();
            }
            return Arrays.stream(s.split("\\s+")).map(String::trim).filter(x -> !x.isEmpty()).toList();
        }
        
        return Collections.singletonList(String.valueOf(v));
    }
    
    /**
     * Get claim as Map (unchecked), or empty map if absent.
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> getClaimAsMap(String name) {
        Jwt jwt = getJwt();
        if (jwt == null) {
            return Collections.emptyMap();
        }
        
        Object v = jwt.getClaim(name);
        return (v instanceof Map<?, ?> m) ? (Map<String, Object>) m : Collections.emptyMap();
    }
    
    // endregion
    
    // region Token Time & Id Helpers
    
    /**
     * Get token issuedAt (iat).
     */
    public static Instant getIssuedAt() {
        Jwt jwt = getJwt();
        return jwt == null ? null : jwt.getIssuedAt();
    }
    
    /**
     * Get token expiresAt (exp).
     */
    public static Instant getExpiresAt() {
        Jwt jwt = getJwt();
        return jwt == null ? null : jwt.getExpiresAt();
    }
    
    /**
     * True if token already expired according to current clock.
     */
    public static boolean isTokenExpired() {
        Instant exp = getExpiresAt();
        return exp != null && Instant.now().isAfter(exp);
    }
    
    /**
     * Seconds from now until expiration (negative if already expired).
     */
    public static Long getExpiresInSeconds() {
        Instant exp = getExpiresAt();
        return exp == null ? null : (exp.getEpochSecond() - Instant.now().getEpochSecond());
    }
    
    /**
     * Get JWT ID (jti), or null.
     */
    public static String getJwtId() {
        Jwt jwt = getJwt();
        return jwt == null ? null : jwt.getClaimAsString(JwtTokenConstants.Claim.JWT_ID);
    }
    
    // endregion
    
    // region OAuth Scopes & Audience
    
    /**
     * Get scopes (supports both "scope" space-delimited and "scp" array/string variants).
     */
    public static Set<String> getScopes() {
        // Primary: standard "scope"
        List<String> scopes = getClaimAsStringList(JwtTokenConstants.Claim.SCOPE);
        if (scopes.isEmpty()) {
            // Fallback: Azure style "scp"
            scopes = getClaimAsStringList(JwtTokenConstants.Claim.SCP);
        }
        
        return new HashSet<>(scopes);
    }
    
    /**
     * Get audience (aud).
     */
    public static Set<String> getAudience() {
        List<String> aud = getClaimAsStringList(JwtTokenConstants.Claim.AUDIENCE);
        return new HashSet<>(aud);
    }
    
    // endregion
    
    // region Keycloak Role Helpers
    
    /**
     * Get realm roles from claim realm_access.roles.
     */
    public static Set<String> getRealmRoles() {
        Map<String, Object> realmAccess = getClaimAsMap(JwtTokenConstants.Claim.REALM_ACCESS);
        Object roles = realmAccess.get(JwtTokenConstants.Claim.ROLES);
        if (roles instanceof Collection<?> c) {
            return c.stream().map(String::valueOf).collect(Collectors.toSet());
        }
        
        return Collections.emptySet();
    }
    
    /**
     * Get client (resource) roles from claim resource_access.{clientId}.roles.
     */
    public static Set<String> getResourceRoles(@NonNull String clientId) {
        Map<String, Object> resourceAccess = getClaimAsMap(JwtTokenConstants.Claim.RESOURCE_ACCESS);
        Object client = resourceAccess.get(clientId);
        if (!(client instanceof Map<?, ?> cm)) {
            return Collections.emptySet();
        }
        
        Object roles = cm.get(JwtTokenConstants.Claim.ROLES);
        if (roles instanceof Collection<?> c) {
            return c.stream().map(String::valueOf).collect(Collectors.toSet());
        }
        
        return Collections.emptySet();
    }
    
    /**
     * Check if token has specified realm role.
     */
    public static boolean hasRealmRole(@NonNull String role) {
        return getRealmRoles().contains(role);
    }
    
    /**
     * Check if token has specified client (resource) role.
     */
    public static boolean hasResourceRole(@NonNull String clientId, @NonNull String role) {
        return getResourceRoles(clientId).contains(role);
    }
    
    // endregion
    
    // region Client / Tenant Helpers
    
    /**
     * Get client id (prefer "azp", fallback "client_id").
     */
    public static String getClientId() {
        String azp = getClaim(JwtTokenConstants.Claim.AUTHORIZED_PARTY, String.class); // "azp"
        if (azp != null) {
            return azp;
        }
        
        return getClaim(JwtTokenConstants.Claim.CLIENT_ID, String.class);
    }
    
    /**
     * Get tenant id by a custom claim key (e.g., "tenant", "tenant_id", etc.).
     */
    public static String getTenantId(@NonNull String tenantClaimKey) {
        return getClaim(tenantClaimKey, String.class);
    }
    
    /**
     * Convenient user identifier: username -> email -> subject.
     */
    public static String getUserIdentifier() {
        String u = getUsername();
        if (u != null && !u.isBlank()) {
            return u;
        }
        
        String e = getEmail();
        if (e != null && !e.isBlank()) {
            return e;
        }
        
        return getSubject();
    }
    
    // endregion
    
    // region JWT Header Helpers
    
    /**
     * Get JWT header by name (e.g., "kid", "alg").
     */
    public static Object getHeader(String name) {
        Jwt jwt = getJwt();
        if (jwt == null) {
            return null;
        }
        
        Map<String, Object> headers = jwt.getHeaders();
        return headers == null ? null : headers.get(name);
    }
    
    /**
     * Get key id (kid) from JWT header.
     */
    public static String getKeyId() {
        Object kid = getHeader(JwtTokenConstants.Header.KEY_ID);
        return kid == null ? null : String.valueOf(kid);
    }
    
    /**
     * Get algorithm (alg) from JWT header.
     */
    public static String getAlgorithm() {
        Object alg = getHeader(JwtTokenConstants.Header.ALGORITHM);
        return alg == null ? null : String.valueOf(alg);
    }
    
    // endregion
    
    // region Issuer Helpers
    
    /**
     * Get issuer as URI, or null if invalid.
     */
    public static URI getIssuerUri() {
        String iss = getIssuer();
        if (iss == null) {
            return null;
        }
        
        try {
            return URI.create(iss);
        } catch (Exception e) {
            return null;
        }
    }
    
    /**
     * Get issuer host (e.g., keycloak.example.com).
     */
    public static String getIssuerHost() {
        URI uri = getIssuerUri();
        return uri == null ? null : uri.getHost();
    }
    
    /**
     * True if token comes from the expected issuer URL (exact match).
     */
    public static boolean isFromIssuer(@NonNull String expectedIssuer) {
        String iss = getIssuer();
        return iss != null && iss.equals(expectedIssuer);
    }
    
    /**
     * True if token realm matches the expected realm.
     */
    public static boolean isFromRealm(@NonNull String expectedRealm) {
        String realm = getRealm();
        return realm != null && realm.equals(expectedRealm);
    }
    
    // endregion
    
    // region Internals
    
    private static String getUsernameFromJwt() {
        Jwt jwt = getJwt();
        return jwt == null ? null : jwt.getClaimAsString(JwtTokenConstants.Claim.PREFERRED_USERNAME);
    }

    private static String getNameFromJwt() {
        Jwt jwt = getJwt();
        return jwt == null ? null : jwt.getClaimAsString(JwtTokenConstants.Claim.NAME);
    }
    private static String getUsernameFromBasic() {
        Authentication auth = getAuthentication();
        if (auth instanceof UsernamePasswordAuthenticationToken && auth.isAuthenticated()) {
            return auth.getName();
        }
        return null;
    }
    
    // endregion
}
