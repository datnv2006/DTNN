package com.fis.logging.filter;

import com.fis.common.util.LoggingUtils;
import com.fis.common.util.ValidationUtils;
import com.fis.core.config.properties.BackendProperties;
import com.fis.core.constants.CoreConstants;
import com.fis.core.constants.CoreHttpHeader;
import com.fis.core.constants.RequestLoggingConstants;
import com.fis.core.http.MutableHttpServletRequest;
import com.fis.logging.config.properties.LoggingProperties;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;
import org.zalando.logbook.autoconfigure.LogbookProperties;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LoggingFilter extends OncePerRequestFilter {
    
    private final LoggingProperties loggingProperties;
    private final BackendProperties backendProperties;
    private final LogbookProperties logbookProperties;
    
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private static final String FORWARDED_FOR_HEADER = "X-Forwarded-For";
    
    private final List<PredicateSpec> mergedLogbookExcludes = new ArrayList<>();
    
    private final Cache<@lombok.NonNull String, Boolean> shouldNotFilterCache =
            Caffeine.newBuilder()
                    .maximumSize(4096)
                    .build();
    
    /**
     * Merge Logbook excludes once on startup.
     */
    @PostConstruct
    public void init() {
        // Check predicate.exclude: supports path + methods
        if (logbookProperties.getPredicate() != null && logbookProperties.getPredicate().getExclude() != null) {
            for (LogbookProperties.LogbookPredicate p : logbookProperties.getPredicate().getExclude()) {
                String path = p.getPath();
                List<String> methods = normalizeMethods(p.getMethods());
                if (StringUtils.hasText(path)) {
                    mergedLogbookExcludes.add(new PredicateSpec(path, methods));
                }
            }
        }
        
        // Merge legacy flat exclude: paths only
        if (logbookProperties.getExclude() != null) {
            for (String path : logbookProperties.getExclude()) {
                if (StringUtils.hasText(path)) {
                    mergedLogbookExcludes.add(new PredicateSpec(path, List.of()));
                }
            }
        }
        log.info("Initialized {} Logbook exclude patterns for LoggingFilter.", mergedLogbookExcludes.size());
    }
    
    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain) throws ServletException, IOException {
        final long startTime = System.currentTimeMillis();
        boolean useCaching = loggingProperties.getFilter().isUseContentCaching();
        
        // Wrap for caching if enabled
        HttpServletRequest req = wrapRequestIfNeeded(request, useCaching);
        HttpServletResponse res = wrapResponseIfNeeded(response, useCaching);
        
        // Ensure X-Request-Id and mutate request if header is missing
        RequestIdResult idResult = ensureRequestId(req);
        req = idResult.request();
        final String requestId = idResult.requestId();
        
        // Bind attributes, MDC, and response header
        bindTracingAttributes(req, startTime, requestId);
        
        // Set requestId to response header
        setRequestIdHeader(res, requestId);
        
        log.info("-> [START] {}", getRequestPath(request));
        
        try {
            filterChain.doFilter(req, res);
        } finally {
            // Flush cached body back to the original response if needed
            copyCachedBodyIfNeeded(res, useCaching);
            
            log.info("<- [END] {} | Status={} | Time={} ms",
                    getRequestPath(request),
                    response.getStatus(),
                    calculateProcessingTime(request));
            
            // Cleanup MDC
            MDC.clear();
        }
    }
    
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String cacheKey = buildShouldNotFilterKey(request);
        return Boolean.TRUE.equals(shouldNotFilterCache.get(cacheKey, k -> {
            String path = request.getRequestURI();
            if (matchesAnySwaggerWhitelist(path)) {
                return true;
            }
            return isExcludedByLogbook(request);
        }));
    }
    
    // region Private Methods
    
    private void setRequestIdHeader(HttpServletResponse res, String requestId) {
        if (backendProperties.getResponse().isSetRequestIdHeader()) {
            res.setHeader(CoreHttpHeader.REQUEST_ID, requestId);
        }
    }
    
    private void bindTracingAttributes(HttpServletRequest request, long startTime, String requestId) {
        request.setAttribute(RequestLoggingConstants.START_TIME_ATTRIBUTE, startTime);
        request.setAttribute(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE, requestId);
        MDC.put(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE, requestId);

        // traceId = requestId: định danh CẢ chuỗi gọi. ensureRequestId() nhận lại header X-Request-Id
        // của bên gọi nếu có, nên giá trị này giữ nguyên khi request đi qua gateway -> service -> service.
        MDC.put(RequestLoggingConstants.TRACE_ID, requestId);

        // spanId = định danh MỘT chặng. Cố ý sinh mới ở mỗi service, KHÔNG nhận từ header —
        // nhận từ header thì mọi chặng trùng nhau và mất khả năng biết chặng nào chậm.
        MDC.put(RequestLoggingConstants.SPAN_ID, UUID.randomUUID().toString());

        MDC.put(RequestLoggingConstants.HTTP_METHOD, request.getMethod());
        MDC.put(RequestLoggingConstants.REQUEST_URI, request.getRequestURI());
        MDC.put(RequestLoggingConstants.CLIENT_IP, resolveClientIp(request));
        MDC.put(RequestLoggingConstants.USER_AGENT, request.getHeader(HttpHeaders.USER_AGENT));
    }

    /**
     * Lấy IP thật của client. Ưu tiên X-Forwarded-For vì mọi request đều qua api-gateway —
     * đọc thẳng getRemoteAddr() sẽ ra IP của gateway, không phải của người dùng.
     * X-Forwarded-For có thể là danh sách "client, proxy1, proxy2" -> phần tử ĐẦU là client.
     */
    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader(FORWARDED_FOR_HEADER);
        if (!ValidationUtils.isNullOrEmpty(forwarded)) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr();
    }
    
    private RequestIdResult ensureRequestId(HttpServletRequest request) {
        String requestId = request.getHeader(CoreHttpHeader.REQUEST_ID);
        if (!ValidationUtils.isNullOrEmpty(requestId)) {
            return new RequestIdResult(request, requestId);
        }
        
        // Generate and inject new id using a mutable wrapper.
        String generated = UUID.randomUUID().toString();
        MutableHttpServletRequest mutable = (request instanceof MutableHttpServletRequest mutableHttpServletRequest)
                ? mutableHttpServletRequest
                : new MutableHttpServletRequest(request);
        mutable.putHeader(CoreHttpHeader.REQUEST_ID, generated);
        return new RequestIdResult(mutable, generated);
    }
    
    private void copyCachedBodyIfNeeded(HttpServletResponse response, boolean useCaching) throws IOException {
        if (useCaching && response instanceof ContentCachingResponseWrapper wrapper) {
            // Important to avoid empty body when wrappers are used.
            wrapper.copyBodyToResponse();
        }
    }
    
    private HttpServletRequest wrapRequestIfNeeded(HttpServletRequest request, boolean useCaching) {
        // Integer.MAX_VALUE = không giới hạn, đúng hành vi constructor 1 tham số (deprecated forRemoval từ Spring 6.2.18)
        return useCaching ? new ContentCachingRequestWrapper(request, Integer.MAX_VALUE) : request;
    }
    
    private HttpServletResponse wrapResponseIfNeeded(HttpServletResponse response, boolean useCaching) {
        return useCaching ? new ContentCachingResponseWrapper(response) : response;
    }
    
    private long calculateProcessingTime(HttpServletRequest request) {
        Object attr = request.getAttribute(RequestLoggingConstants.START_TIME_ATTRIBUTE);
        if (attr instanceof Long start) {
            return LoggingUtils.getElapsedMs(start);
        }
        
        return -1;
    }
    
    private String getRequestPath(HttpServletRequest request) {
        return request.getMethod() + " " + request.getRequestURI();
    }
    
    private List<String> normalizeMethods(List<String> input) {
        if (input == null || input.isEmpty()) {
            return List.of();
        }
        List<String> out = new ArrayList<>(input.size());
        for (String m : input) {
            if (StringUtils.hasText(m)) {
                out.add(m.trim().toUpperCase(Locale.ROOT));
            }
        }
        return out;
    }
    
    private boolean matchesAnySwaggerWhitelist(String path) {
        for (String pattern : CoreConstants.SWAGGER_WHITELIST) {
            if (pattern != null && PATH_MATCHER.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }
    
    private boolean isExcludedByLogbook(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = safeUpper(request.getMethod());
        for (PredicateSpec spec : mergedLogbookExcludes) {
            if (PATH_MATCHER.match(spec.path(), path)
                    && (spec.methods().isEmpty() || spec.methods().contains(method))) {
                return true;
            }
        }
        return false;
    }
    
    private String safeUpper(String s) {
        return s == null ? "" : s.toUpperCase(Locale.ROOT);
    }
    
    private String buildShouldNotFilterKey(HttpServletRequest request) {
        String method = request.getMethod() == null ? "" : request.getMethod();
        String uri = request.getRequestURI() == null ? "" : request.getRequestURI();
        return method + ":" + uri;
    }
    
    private record RequestIdResult(HttpServletRequest request, String requestId) {
    }
    
    private record PredicateSpec(String path, List<String> methods) {
    }
    
    // endregion
}
