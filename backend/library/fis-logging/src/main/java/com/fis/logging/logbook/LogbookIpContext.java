package com.fis.logging.logbook;

import com.fis.core.http.IpResolutionContext;
import org.zalando.logbook.HttpHeaders;
import org.zalando.logbook.HttpRequest;

/**
 * @author Phuc Vu Minh
 * @since 05/09/2025
 */
public record LogbookIpContext(HttpRequest request) implements IpResolutionContext {
    
    @Override
    public String getHeader(String name) {
        if (request == null) {
            return null;
        }
        HttpHeaders headers = request.getHeaders();
        return headers != null ? headers.getFirst(name) : null;
    }
    
    @Override
    public String getRemoteAddr() {
        return request != null ? request.getRemote() : null;
    }
}
