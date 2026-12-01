package com.fis.core.http;

/**
 * Minimal abstraction that supplies request headers and remote address
 * for client-IP resolution across different HTTP stacks (Servlet, Logbook, etc.).
 *
 * @author Phuc Vu Minh
 * @since 05/09/2025
 */
public interface IpResolutionContext {
    
    /**
     * Return the first header value for the given name, or {@code null} if absent.
     */
    String getHeader(String name);
    
    /**
     * Return the peer/remote address (may include a port depending on the stack),
     * or {@code null} if unknown.
     */
    String getRemoteAddr();
}
