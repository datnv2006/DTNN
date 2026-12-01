package com.fis.logging.filter;

import com.fis.common.util.ValidationUtils;
import com.fis.core.constants.RequestLoggingConstants;
import com.fis.core.util.CoreUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Điền {@code user_id} và {@code actor} vào MDC cho log JSON theo chuẩn liên danh.
 *
 * <p><b>Vì sao phải là filter RIÊNG, không gộp vào {@link LoggingFilter}:</b> {@code LoggingFilter}
 * chạy ở {@link Ordered#HIGHEST_PRECEDENCE} — thời điểm đó chuỗi filter của Spring Security CHƯA
 * chạy, nên {@code SecurityContextHolder} còn rỗng và mọi lời gọi lấy user đều trả null. Filter này
 * để ở {@link Ordered#LOWEST_PRECEDENCE} nên nằm TRONG cùng, sau khi security đã xác thực xong.
 *
 * <p>Dùng {@link CoreUtils} (truy cập security qua reflection) thay vì import thẳng
 * {@code SecurityUtils}: module {@code fis-logging} không phụ thuộc {@code fis-security}, và có
 * service không bật security — import cứng là vỡ lúc khởi động.
 */
@Slf4j
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class MdcUserFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        try {
            bindUserAttributes();
            filterChain.doFilter(request, response);
        } finally {
            // CỐ Ý chỉ xoá 2 khoá của chính filter này, KHÔNG xoá toàn bộ MDC.
            // LoggingFilter bọc ngoài còn cần traceId/spanId để ghi dòng log "[END]" ở finally của nó,
            // nên xoá cả map ở đây sẽ làm dòng kết thúc request mất traceId.
            MDC.remove(RequestLoggingConstants.USER_ID);
            MDC.remove(RequestLoggingConstants.ACTOR);
        }
    }

    /**
     * {@code user_id} lấy từ {@code sub} của JWT (định danh bền, không đổi khi người dùng đổi tên
     * đăng nhập). {@code actor} lấy username cho người đọc log dễ hiểu, thiếu thì rơi về {@code sub}.
     */
    private void bindUserAttributes() {
        if (!CoreUtils.isSecurityEnabled()) {
            return;
        }
        try {
            String subject = CoreUtils.getSubject();
            String username = CoreUtils.getUsername();

            if (!ValidationUtils.isNullOrEmpty(subject)) {
                MDC.put(RequestLoggingConstants.USER_ID, subject);
            }
            String actor = !ValidationUtils.isNullOrEmpty(username) ? username : subject;
            if (!ValidationUtils.isNullOrEmpty(actor)) {
                MDC.put(RequestLoggingConstants.ACTOR, actor);
            }
        } catch (Exception e) {
            // Không để việc ghi log làm vỡ request. Chỉ log debug vì với request chưa xác thực
            // (login, health check) thì đây là trạng thái bình thường, không phải lỗi.
            log.debug("Không lấy được thông tin người dùng cho MDC: {}", e.getMessage());
        }
    }
}
