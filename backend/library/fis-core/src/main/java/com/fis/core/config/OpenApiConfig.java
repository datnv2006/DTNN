package com.fis.core.config;

import com.fis.core.config.properties.BackendProperties;
import com.fis.core.constants.CoreHttpHeader;
import com.fis.core.util.CoreUtils;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.apache.commons.text.WordUtils;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(value = "springdoc.swagger-ui.enabled", havingValue = "true", matchIfMissing = true)
public class OpenApiConfig {
    
    private final BackendProperties backendProperties;
    private final SwaggerUiConfigProperties swaggerUiConfigProperties;
    
    @Value("${spring.application.name:Backend}")
    private String appName;
    
    @PostConstruct
    public void init() {
        swaggerUiConfigProperties.setDocExpansion("none");
        swaggerUiConfigProperties.setOperationsSorter("alpha");
        swaggerUiConfigProperties.setTagsSorter("alpha");
        swaggerUiConfigProperties.setDisplayRequestDuration(true);
    }
    
    @Bean
    public OpenAPI customOpenAPI() {
        String title = WordUtils.capitalize(appName);
        String bearerAuth = "Bearer Token";
        String tenantId = "Tenant Id";
        String languageHeader = "Language";
        
        SecurityRequirement securityRequirement = new SecurityRequirement();
        securityRequirement.addList(bearerAuth);
        securityRequirement.addList(languageHeader);
        
        Map<String, SecurityScheme> schemes = new LinkedHashMap<>();
        schemes.put(bearerAuth, getBearerAuthScheme());
        schemes.put(languageHeader, createSecurityScheme(backendProperties.getHttpHeaderName().getLanguage()));
        
        if (CoreUtils.isMultiTenantEnabled()) {
            securityRequirement.addList(tenantId);
            schemes.put(tenantId, createSecurityScheme(CoreHttpHeader.TENANT_ID));
        }
        
        return new OpenAPI()
                .info(new Info()
                        .title(title + " API")
                        .version("1.0")
                        .description("API documentation for the " + title))
                .addSecurityItem(securityRequirement)
                .components(new Components().securitySchemes((schemes)));
    }
    
    private SecurityScheme getBearerAuthScheme() {
        return new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT");
    }
    
    private SecurityScheme createSecurityScheme(String name) {
        return new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(SecurityScheme.In.HEADER)
                .name(name);
    }
}
