package com.fis.bpm.client.interceptor;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.lang.NonNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Basic auth interceptor that sets Authorization header only when it's missing.
 * This preserves any pre-existing Authorization injected by other components.
 *
 * @author Phuc Vu Minh
 * @since 24/09/2025
 */
public record ClientBasicAuthInterceptor(@NonNull String username, @NonNull String password)
        implements ClientHttpRequestInterceptor {

    @Override
    @NonNull
    public ClientHttpResponse intercept(@NonNull HttpRequest request,
                                        @NonNull byte[] body,
                                        @NonNull ClientHttpRequestExecution execution) throws IOException {
        HttpHeaders headers = request.getHeaders();
        if (!headers.containsKey(HttpHeaders.AUTHORIZATION)) {
            headers.setBasicAuth(username, password, StandardCharsets.UTF_8);
        }
        return execution.execute(request, body);
    }
}
