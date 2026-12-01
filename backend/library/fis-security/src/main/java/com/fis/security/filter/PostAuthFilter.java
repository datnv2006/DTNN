package com.fis.security.filter;

import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Marker abstract class for post-authentication filters.
 *
 * @author Phuc Vu Minh
 * @since 07/11/2025
 */
public abstract class PostAuthFilter extends OncePerRequestFilter implements Ordered {
    
    /**
     * Defines the execution order in the filter chain when multiple
     * post-authentication filters are present.
     * <p>
     * Default: {@link Ordered#LOWEST_PRECEDENCE} (runs last).
     * </p>
     *
     * @return the order value of the filter
     */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
