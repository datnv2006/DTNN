package com.fis.core.http;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.util.*;

/**
 * @author Phuc Vu Minh
 * @since 02/08/2025
 */
public class MutableHttpServletRequest extends HttpServletRequestWrapper {
    
    // Map to hold custom header name/value pairs
    private final Map<String, String> customHeaders = new HashMap<>();
    
    /**
     * Constructs a request object wrapping the given request.
     *
     * @param request The request to wrap
     * @throws IllegalArgumentException if the request is null
     */
    public MutableHttpServletRequest(HttpServletRequest request) {
        super(request);
    }
    
    /**
     * Add a header with given name and value.
     */
    public void putHeader(String name, String value) {
        customHeaders.put(name, value);
    }
    
    @Override
    public String getHeader(String name) {
        String headerValue = customHeaders.get(name);
        if (headerValue != null) {
            return headerValue;
        }
        return super.getHeader(name);
    }
    
    @Override
    public Enumeration<String> getHeaders(String name) {
        if (customHeaders.containsKey(name)) {
            return Collections.enumeration(Collections.singletonList(customHeaders.get(name)));
        }
        return super.getHeaders(name);
    }
    
    @Override
    public Enumeration<String> getHeaderNames() {
        // Combine custom header names with the original ones
        Set<String> names = new LinkedHashSet<>(customHeaders.keySet());
        Enumeration<String> original = super.getHeaderNames();
        while (original.hasMoreElements()) {
            names.add(original.nextElement());
        }
        return Collections.enumeration(names);
    }
}
