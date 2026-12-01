package com.fis.security.keycloak;

import com.fis.security.config.properties.KeycloakProperties;
import com.fis.security.constants.JwtTokenConstants;
import com.fis.security.constants.SecurityConstants;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.*;
import java.util.stream.Collectors;

/**
 * @author Phuc Vu Minh
 * @since 20/08/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class KeycloakRoleExtractor {
    
    public static Collection<GrantedAuthority> extract(@NonNull Jwt jwt, @NonNull KeycloakProperties props) {
        Set<String> roles = new LinkedHashSet<>();
        
        if (props.isMapRealmRoles()) {
            roles.addAll(readRealmRoles(jwt));
        }
        if (props.isMapClientRoles()) {
            roles.addAll(readClientRoles(jwt, props));
        }
        
        String prefix = Optional.ofNullable(props.getRolePrefix()).orElse(SecurityConstants.ROLE_PREFIX);
        return roles.stream()
                .filter(r -> r != null && !r.isBlank())
                .map(r -> r.startsWith(prefix) ? r : prefix + r)
                .map(String::toUpperCase)
                .distinct()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
    }
    
    private static Set<String> readRealmRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaim(JwtTokenConstants.Claim.REALM_ACCESS);
        Object rolesObj = realmAccess == null ? null : realmAccess.get(JwtTokenConstants.Claim.ROLES);
        if (rolesObj instanceof Collection<?> c) {
            return c.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        }
        return Set.of();
    }
    
    private static Set<String> readClientRoles(Jwt jwt, KeycloakProperties props) {
        Map<String, Object> resourceAccess = jwt.getClaim(JwtTokenConstants.Claim.RESOURCE_ACCESS);
        if (resourceAccess == null) {
            return Set.of();
        }
        
        String clientId = props.getClientId();
        if (clientId == null && props.isFallbackToAzp()) {
            clientId = jwt.getClaimAsString(JwtTokenConstants.Claim.AUTHORIZED_PARTY);
        }
        if (clientId == null) {
            return Set.of();
        }
        
        Object clientSection = resourceAccess.get(clientId);
        if (!(clientSection instanceof Map<?, ?> m)) {
            return Set.of();
        }
        
        Object rolesObj = m.get(JwtTokenConstants.Claim.ROLES);
        if (rolesObj instanceof Collection<?> c) {
            return c.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        }
        return Set.of();
    }
}
