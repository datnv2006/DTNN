package com.fis.security.config;

import com.fis.core.config.properties.BackendProperties;
import com.fis.security.config.properties.KeycloakProperties;
import com.fis.security.config.properties.SecurityProperties;
import com.fis.security.crypto.PlainNoOpPasswordEncoder;
import com.fis.security.filter.PostAuthFilter;
import com.fis.security.handler.CustomAccessDeniedHandler;
import com.fis.security.handler.CustomAuthenticationEntryPoint;
import com.fis.security.keycloak.KeycloakRoleExtractor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.resource.OAuth2ResourceServerConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.crypto.scrypt.SCryptPasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtIssuerAuthenticationManagerResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.util.CollectionUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.springframework.security.crypto.password.Pbkdf2PasswordEncoder.SecretKeyFactoryAlgorithm.PBKDF2WithHmacSHA256;

/**
 * @author Phuc Vu Minh
 * @since 20/08/2025
 */
@Configuration
@RequiredArgsConstructor
@EnableMethodSecurity(securedEnabled = true, jsr250Enabled = true)
public class SecurityConfig {
    
    private final BackendProperties backendProperties;
    private final SecurityProperties securityProperties;
    private final KeycloakProperties keycloakProperties;
    
    // Cache decoders per issuer
    private final Map<String, JwtDecoder> decoderCache = new ConcurrentHashMap<>();
    
    /**
     * Build the security filter chain with concise, modular configuration.
     *
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   AccessDeniedHandler deniedHandler,
                                                   AuthenticationEntryPoint entryPoint,
                                                   JwtAuthenticationConverter jwtAuthConverter,
                                                   AuthorizationManager<RequestAuthorizationContext> customAuthz,
                                                   ObjectProvider<List<PostAuthFilter>> postAuthFilters) throws Exception {
        // API stateless xác thực bằng JWT Bearer trên header, không dùng cookie phiên ⇒ không cần CSRF
        http.csrf(AbstractHttpConfigurer::disable) // NOSONAR java:S4502
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .accessDeniedHandler(deniedHandler)
                        .authenticationEntryPoint(entryPoint))
                .authorizeHttpRequests(authz -> applyAuthorization(authz, customAuthz));
        
        if (securityProperties.isRequireAuthentication()) {
            http.oauth2ResourceServer(oauth -> configureResourceServer(oauth, entryPoint, deniedHandler, jwtAuthConverter));
        }
        
        if (backendProperties.getCors().isEnabled()) {
            http.cors(Customizer.withDefaults());
        }
        
        // No-op, just to avoid default login page
        http.httpBasic(Customizer.withDefaults());
        
        configurePostAuthFilters(http, postAuthFilters);
        
        return http.build();
    }
    
    // region Beans
    
    /**
     * Default AuthenticationEntryPoint for 401 (override this bean if needed).
     */
    @Bean
    @ConditionalOnMissingBean
    public AuthenticationEntryPoint authenticationEntryPoint() {
        return new CustomAuthenticationEntryPoint();
    }
    
    /**
     * Default AccessDeniedHandler for 403 (override this bean if needed).
     */
    @Bean
    @ConditionalOnMissingBean
    public AccessDeniedHandler accessDeniedHandler() {
        return new CustomAccessDeniedHandler();
    }
    
    /**
     * Convert Keycloak roles to Spring authorities.
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> KeycloakRoleExtractor.extract(jwt, keycloakProperties));
        return converter;
    }
    
    /**
     * CUSTOM mode: default NO-OP (always allow after authentication).
     * Override with @Primary bean to enforce DB-based permissions, etc.
     */
    @Bean
    @ConditionalOnMissingBean
    public AuthorizationManager<RequestAuthorizationContext> customAuthorizationManager() {
        return (authentication, context) -> new AuthorizationDecision(true);
    }
    
    /**
     * Delegating PasswordEncoder whose default id is driven by enum config.
     * <p>
     * Supported ids: bcrypt, noop, pbkdf2, scrypt, argon2.
     */
    @Bean
    @ConditionalOnMissingBean
    public PasswordEncoder passwordEncoder(SecurityProperties props) {
        String defaultId = props.getBasicPasswordEncoderId().id();
        
        Map<String, PasswordEncoder> encoders = new HashMap<>();
        
        // BCrypt (recommended default in prod)
        encoders.put(SecurityProperties.PasswordEncoderId.BCRYPT.id(), new BCryptPasswordEncoder());
        
        // NOOP (dev only) - custom class (không dùng class deprecated)
        encoders.put(SecurityProperties.PasswordEncoderId.NOOP.id(), new PlainNoOpPasswordEncoder());
        
        // PBKDF2: secret="", salt=16, iter=310_000, algo=PBKDF2WithHmacSHA256
        encoders.put(
                SecurityProperties.PasswordEncoderId.PBKDF2.id(),
                new Pbkdf2PasswordEncoder("", 16, 310_000, PBKDF2WithHmacSHA256)
        );
        
        // SCrypt: N=65536, r=8, p=1, keyLen=32, saltLen=16. Tham số nằm trong chuỗi băm nên hash {scrypt} cũ
        // (N=16384) vẫn khớp được; chỉ hash MỚI dùng N mới.
        encoders.put(
                SecurityProperties.PasswordEncoderId.SCRYPT.id(),
                SCryptPasswordEncoder.defaultsForSpringSecurity_v5_8()
        );
        
        // Argon2: saltLen=16, hashLen=32, parallelism=1, memory=4096 KB, iterations=3
        encoders.put(
                SecurityProperties.PasswordEncoderId.ARGON2.id(),
                new Argon2PasswordEncoder(16, 32, 1, 4_096, 3)
        );
        
        DelegatingPasswordEncoder dpe = new DelegatingPasswordEncoder(defaultId, encoders);
        
        // Fallback for hashes without {id} prefix (use bcrypt to verify)
        dpe.setDefaultPasswordEncoderForMatches(encoders.get(SecurityProperties.PasswordEncoderId.BCRYPT.id()));
        
        return dpe;
    }
    
    /**
     * Build an InMemoryUserDetailsManager from `backend.security.basic-users`.
     * <p>
     * Rules:<br>
     * - If a password already starts with "{id}", it is used as-is.<br>
     * - If not, it is encoded using the configured default id.<br>
     * - Disabled users are skipped.
     */
    @Bean
    @ConditionalOnMissingBean(UserDetailsService.class)
    public UserDetailsService userDetailsService(PasswordEncoder encoder) {
        InMemoryUserDetailsManager manager = new InMemoryUserDetailsManager();
        
        List<SecurityProperties.BasicUser> users = securityProperties.getBasicUsers();
        if (!CollectionUtils.isEmpty(users)) {
            for (SecurityProperties.BasicUser u : users) {
                if (!u.isEnabled()) {
                    continue;
                }
                String encoded = normalizePassword(
                        u.getPassword(),
                        encoder,
                        securityProperties.getBasicPasswordEncoderId()
                );
                String[] roles = (u.getRoles() == null || u.getRoles().isEmpty())
                        ? new String[0]
                        : u.getRoles().toArray(new String[0]);
                
                manager.createUser(
                        User.withUsername(u.getUsername())
                                .password(encoded)
                                .roles(roles)
                                .build()
                );
            }
        }
        
        return manager;
    }
    
    @Bean
    @ConditionalOnProperty(prefix = "backend.cors", name = "enabled", havingValue = "true", matchIfMissing = true)
    public CorsConfigurationSource corsConfigurationSource() {
        BackendProperties.Cors c = backendProperties.getCors();
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        for (String p : c.getPathPatterns()) {
            CorsConfiguration cfg = new CorsConfiguration();
            cfg.setAllowedOrigins(c.getAllowedOrigins());
            cfg.setAllowedMethods(c.getAllowedMethods());
            cfg.setAllowedHeaders(c.getAllowedHeaders());
            cfg.setExposedHeaders(List.of(
                    "fileName", "Content-Disposition",
                    "X-Imported-Count", "X-Total-Count", "X-Error-Count"));
            source.registerCorsConfiguration(p, cfg);
        }
        return source;
    }
    
    // endregion
    
    // region Internals
    
    /**
     * Apply whitelist and authentication/authorization toggles.
     */
    private void applyAuthorization(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authz,
                                    AuthorizationManager<RequestAuthorizationContext> customAuthz) {
        // Whitelist: permitAll first
        String[] wl = securityProperties.getEffectiveWhitelist();
        
        if (wl.length > 0) {
            authz.requestMatchers(wl).permitAll();
        }
        
        // Permit preflight early (important for browsers)
        authz.requestMatchers(CorsUtils::isPreFlightRequest).permitAll();
        
        // Authentication toggle
        if (securityProperties.isRequireAuthentication()) {
            // Authorization toggle
            switch (securityProperties.getAuthorizationMode()) {
                case CUSTOM -> authz.anyRequest().access(customAuthz);
                case NONE, ROLES -> authz.anyRequest().authenticated();
            }
        } else {
            authz.anyRequest().permitAll();
        }
    }
    
    /**
     * Configure OAuth2 Resource Server for DEFAULT (fixed issuer) or AMR (multi-issuer).
     */
    private void configureResourceServer(OAuth2ResourceServerConfigurer<HttpSecurity> oauth,
                                         AuthenticationEntryPoint entryPoint,
                                         AccessDeniedHandler deniedHandler,
                                         JwtAuthenticationConverter jwtAuthConverter) {
        applyResourceServerHandlers(oauth, entryPoint, deniedHandler);
        
        if (keycloakProperties.getResolver() == KeycloakProperties.ResolverMode.DEFAULT) {
            // Fixed issuer
            JwtDecoder decoder = defaultDecoder();
            oauth.jwt(jwt -> {
                jwt.decoder(decoder);
                if (securityProperties.getAuthorizationMode() == SecurityProperties.AuthorizationMode.ROLES) {
                    jwt.jwtAuthenticationConverter(jwtAuthConverter);
                }
            });
        } else {
            // Multi-issuer by 'iss'
            JwtIssuerAuthenticationManagerResolver amr = new JwtIssuerAuthenticationManagerResolver(this::authenticationManagerForIssuer);
            oauth.authenticationManagerResolver(amr);
        }
    }
    
    private AuthenticationManager authenticationManagerForIssuer(String issuer) {
        // Allowlist issuers if configured
        List<String> trusted = keycloakProperties.getTrustedIssuers();
        if (!CollectionUtils.isEmpty(trusted) && !trusted.contains(issuer)) {
            throw new IllegalArgumentException("Untrusted issuer: " + issuer);
        }
        
        JwtDecoder decoder = decoderCache.computeIfAbsent(issuer, this::buildDecoderForIssuer);
        JwtAuthenticationProvider provider = new JwtAuthenticationProvider(decoder);
        if (securityProperties.getAuthorizationMode() == SecurityProperties.AuthorizationMode.ROLES) {
            provider.setJwtAuthenticationConverter(jwtAuthenticationConverter());
        }
        
        return provider::authenticate;
    }
    
    private JwtDecoder defaultDecoder() {
        String issuer = keycloakProperties.getIssuerUri();
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalStateException("keycloak.issuer-uri must be set when resolver=DEFAULT.");
        }
        return decoderCache.computeIfAbsent(issuer, this::buildDecoderForIssuer);
    }
    
    private JwtDecoder buildDecoderForIssuer(@NonNull String issuer) {
        // Use OIDC discovery at {issuer}/.well-known/openid-configuration
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withIssuerLocation(issuer).build();
        
        JwtTimestampValidator ts = new JwtTimestampValidator(keycloakProperties.getClockSkew());
        JwtIssuerValidator iss = new JwtIssuerValidator(issuer);
        
        // Add validator
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(ts, iss);
        
        decoder.setJwtValidator(validator);
        return decoder;
    }
    
    /**
     * Apply common handlers for OAuth2 Resource Server (401/403).
     * Use this for both DEFAULT (fixed decoder) and AMR (multi-issuer) branches.
     */
    private void applyResourceServerHandlers(OAuth2ResourceServerConfigurer<HttpSecurity> oauth,
                                             AuthenticationEntryPoint entryPoint,
                                             AccessDeniedHandler deniedHandler) {
        oauth.authenticationEntryPoint(entryPoint)
                .accessDeniedHandler(deniedHandler);
    }
    
    /**
     * Normalize a password from properties:<br>
     * - If already has "{id}" prefix -> return unchanged.<br>
     * - If default id is NOOP -> prefix "{noop}".<br>
     * - Otherwise -> encode with the provided PasswordEncoder (produces "{id}...").
     */
    private String normalizePassword(String rawOrPrefixed,
                                     PasswordEncoder encoder,
                                     SecurityProperties.PasswordEncoderId defaultId) {
        if (rawOrPrefixed == null || rawOrPrefixed.isBlank()) {
            throw new IllegalArgumentException("In-memory user password must not be blank.");
        }
        if (rawOrPrefixed.startsWith("{")) {
            return rawOrPrefixed;
        }
        if (defaultId == SecurityProperties.PasswordEncoderId.NOOP) {
            return "{noop}" + rawOrPrefixed;
        }
        return encoder.encode(rawOrPrefixed);
    }
    
    /**
     * Configure PostAuthFilter instances if feature toggle is enabled.
     * <p>
     * - Only runs when the master toggle is turned on.
     * - Filters must implement {@link PostAuthFilter} and be registered as beans.
     * - Filters are ordered and added after {@link BearerTokenAuthenticationFilter},
     *   ensuring that authentication is already available in the security context.
     * </p>
     */
    private void configurePostAuthFilters(HttpSecurity http,
                                          ObjectProvider<List<PostAuthFilter>> postAuthFilters) {
        if (!securityProperties.getPostAuthFilter().isEnabled()) {
            return;
        }
        
        List<PostAuthFilter> filters = postAuthFilters.getIfAvailable();
        if (CollectionUtils.isEmpty(filters)) {
            return;
        }
        
        filters.sort(AnnotationAwareOrderComparator.INSTANCE);
        for (PostAuthFilter filter : filters) {
            http.addFilterAfter(filter, BearerTokenAuthenticationFilter.class);
        }
    }
    
    // endregion
}
