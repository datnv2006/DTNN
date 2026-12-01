package com.fis.core.handler;

import com.fis.core.config.properties.RestClientProperties;
import com.fis.core.util.ApplicationContextUtils;
import org.springframework.http.HttpStatusCode;
import org.springframework.lang.NonNull;
import org.springframework.web.client.DefaultResponseErrorHandler;

import java.util.Set;

/**
 * @author Phuc Vu Minh
 * @since 18/08/2025
 */
public class GlobalRestClientErrorHandler extends DefaultResponseErrorHandler {
    
    private final Set<Integer> nonErrorStatuses;
    
    public GlobalRestClientErrorHandler() {
        RestClientProperties restClientProperties = ApplicationContextUtils.getBean(RestClientProperties.class);
        nonErrorStatuses = restClientProperties.getNonErrorStatuses();
    }
    
    @Override
    protected boolean hasError(@NonNull HttpStatusCode statusCode) {
        return !nonErrorStatuses.contains(statusCode.value()) && super.hasError(statusCode);
    }
}
