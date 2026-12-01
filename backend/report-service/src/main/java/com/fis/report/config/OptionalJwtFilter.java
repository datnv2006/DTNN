package com.fis.report.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Nhận diện người dùng khi report-service chạy {@code backend.security.require-authentication=false}.
 *
 * <p>Ở chế độ đó fis-security KHÔNG bật resource server ⇒ token FE gửi kèm bị bỏ qua: {@code CoreUtils.getUsername()}
 * trả null (bản báo cáo không có {@code CREATED_BY}, bước "Người lập biểu" không giao được), không đọc được claim
 * {@code warehouseId} (Đơn vị theo user). Filter này giải mã header {@code Authorization: Bearer} — KIỂM chữ ký + hạn
 * dùng bằng khoá của issuer — và đặt {@link JwtAuthenticationToken} vào SecurityContext. Không chặn request nào:
 * thiếu / sai token thì để nguyên ẩn danh như trước. Chế độ bắt xác thực đã có resource server lo nên bỏ qua.</p>
 */
@Slf4j
@Component
public class OptionalJwtFilter extends OncePerRequestFilter {

    private static final String BEARER = "Bearer ";
    private static final String USERNAME_CLAIM = "preferred_username";

    private final String issuerUri;
    private final boolean requireAuthentication;
    private final AtomicReference<JwtDecoder> decoder = new AtomicReference<>();

    public OptionalJwtFilter(@Value("${keycloak.issuer-uri:}") String issuerUri,
                             @Value("${backend.security.require-authentication:true}") boolean requireAuthentication) {
        this.issuerUri = issuerUri;
        this.requireAuthentication = requireAuthentication;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (!requireAuthentication && !issuerUri.isBlank() && header != null && header.startsWith(BEARER)
                && isAnonymous(SecurityContextHolder.getContext().getAuthentication())) {
            try {
                Jwt jwt = decoder().decode(header.substring(BEARER.length()).trim());
                SecurityContextHolder.getContext().setAuthentication(
                        new JwtAuthenticationToken(jwt, List.of(), jwt.getClaimAsString(USERNAME_CLAIM)));
            } catch (JwtException | IllegalArgumentException e) {
                log.debug("Bỏ qua token không hợp lệ ({}): {}", request.getRequestURI(), e.getMessage());
            }
        }
        chain.doFilter(request, response);
    }

    private static boolean isAnonymous(Authentication auth) {
        return auth == null || auth instanceof AnonymousAuthenticationToken || !auth.isAuthenticated();
    }

    /** Dựng lười: lần đầu mới gọi issuer lấy cấu hình + khoá, service không phụ thuộc Keycloak lúc khởi động. */
    private JwtDecoder decoder() {
        JwtDecoder d = decoder.get();
        if (d == null) {
            // khoá để chỉ 1 luồng gọi issuer; build lỗi thì không gán, lần sau thử lại
            synchronized (this) {
                d = decoder.get();
                if (d == null) {
                    d = NimbusJwtDecoder.withIssuerLocation(issuerUri).build();
                    decoder.set(d);
                }
            }
        }
        return d;
    }
}
