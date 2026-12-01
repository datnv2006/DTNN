package com.fis.configengine.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Locale;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Giữ nguyên thân multipart của proxy ký số SIM. {@code DispatcherServlet} tự phân tích mọi request
 * {@code multipart/*} (ăn hết luồng + chặn theo {@code spring.servlet.multipart.max-*}) nên proxy không còn gì để chuyển
 * tiếp. Với đường {@code /sim-sign/proxy/**}, bộ lọc này giấu kiểu multipart (đổi thành {@code application/octet-stream})
 * trước khi tới Spring và để kiểu thật ở thuộc tính {@link #REAL_CONTENT_TYPE} cho controller chuyển tiếp nguyên văn,
 * kể cả {@code boundary}.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class SimSignRawBodyFilter extends OncePerRequestFilter {

    public static final String REAL_CONTENT_TYPE = SimSignRawBodyFilter.class.getName() + ".contentType";
    private static final String PROXY_MARK = "/sim-sign/proxy/";
    private static final String HIDDEN = "application/octet-stream";

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String type = request.getContentType();
        return !request.getRequestURI().contains(PROXY_MARK)
                || type == null || !type.toLowerCase(Locale.ROOT).startsWith("multipart/");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        request.setAttribute(REAL_CONTENT_TYPE, request.getContentType());
        chain.doFilter(new HiddenMultipart(request), response);
    }

    private static final class HiddenMultipart extends HttpServletRequestWrapper {

        HiddenMultipart(HttpServletRequest request) {
            super(request);
        }

        @Override
        public String getContentType() {
            return HIDDEN;
        }

        @Override
        public String getHeader(String name) {
            return "Content-Type".equalsIgnoreCase(name) ? HIDDEN : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            return "Content-Type".equalsIgnoreCase(name) ? Collections.enumeration(Collections.singletonList(HIDDEN))
                    : super.getHeaders(name);
        }
    }
}
