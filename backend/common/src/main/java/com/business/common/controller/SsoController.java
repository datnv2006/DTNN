package com.business.common.controller;

import com.business.common.config.SsoProperties;
import com.business.common.dto.SsoLoginTicket;
import com.business.common.model.request.SsoRefreshRequest;
import com.business.common.model.response.SsoLoginResponse;
import com.business.common.service.SsoService;
import com.fis.core.http.ResponseBuilder;
import com.fis.core.util.JwtUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.WebUtils;

import jakarta.servlet.http.Cookie;

/**
 * Endpoint đăng nhập SSO Keycloak.
 *
 * @author system
 */
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "sso.api", name = "enabled", havingValue = "true")
@Tag(name = "SsoController", description = "Đăng nhập / đăng xuất / làm mới token qua Keycloak")
public class SsoController {

    private static final String COOKIE_PATH = "/";
    private final SsoService ssoService;
    private final SsoProperties ssoProperties;

    /**
     * Bước 1: FE lấy URL để điều hướng cả trang sang Keycloak.
     */
    @GetMapping("/auth/sso/login")
    @Operation(summary = "Lấy URL đăng nhập Keycloak")
    public ResponseEntity<Object> login(@RequestParam(required = false) String redirectUri,
                                        HttpServletRequest request,
                                        HttpServletResponse response) {
        SsoLoginTicket ticket = ssoService.buildLoginUrl(redirectUri, readBrowserId(request));
        // Ghi lại mỗi lần đăng nhập để gia hạn maxAge; giá trị có thể là mã CŨ đọc từ cookie.
        writeBrowserCookie(response, ticket.browserId());
        return ResponseBuilder.ok(SsoLoginResponse.builder().redirectUrl(ticket.redirectUrl()).build());
    }

    /**
     * Bước 2: FE chuyển tiếp {@code ?code=&state=} nhận được từ Keycloak xuống đây để đổi token.
     */
    @GetMapping("/auth/sso/callback")
    @Operation(summary = "Đổi authorization code lấy token")
    public ResponseEntity<Object> callback(@RequestParam String code,
                                           @RequestParam String state,
                                           @RequestParam(required = false) String iss,
                                           HttpServletRequest request) {
        return ResponseBuilder.ok(ssoService.exchangeCode(code, state, iss, readBrowserId(request)));
    }

    /**
     * Làm mới access token: Khi người dùng đã đăng nhập và token đã hết hạn.
     */
    @PostMapping("/auth/refresh-token")
    @Operation(summary = "Làm mới access token")
    public ResponseEntity<Object> refresh(@RequestBody(required = false) SsoRefreshRequest body) {
        return ResponseBuilder.ok(ssoService.refresh(body == null ? null : body.getRefreshToken()));
    }

    /**
     * Đăng xuất: Xóa cookie và redirect về trang đăng nhập.
     */
    @GetMapping("/api/v1/users/logout")
    @Operation(summary = "Đăng xuất")
    public ResponseEntity<Object> logout(HttpServletRequest request) {
        ssoService.logout(JwtUtils.extractBearerToken(request));
        return ResponseBuilder.ok("Đăng xuất thành công");
    }

    /** 
     * Thông tin người dùng hiện tại, trích từ access token đang gửi kèm. 
     * Khi người dùng đã đăng nhập và token đã hết hạn.
     */
    @GetMapping("/auth/sso/me")
    @Operation(summary = "Thông tin người dùng hiện tại")
    public ResponseEntity<Object> me(HttpServletRequest request) {
        return ResponseBuilder.ok(ssoService.currentUser(JwtUtils.extractBearerToken(request)));
    }

    /** Hồ sơ tối thiểu của người dùng hiện tại, không lấy dữ liệu từ URL callback. */
    //    dữ liệu đang lấy từ user metadata trên keycloak
    @GetMapping("/auth/me")
    @Operation(summary = "Lấy hồ sơ người dùng hiện tại")
    public ResponseEntity<Object> profile(HttpServletRequest request) {
        return ResponseBuilder.ok(ssoService.currentProfile(JwtUtils.extractBearerToken(request)));
    }

    private String readBrowserId(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, ssoProperties.getBrowserCookie().getName());
        return cookie == null ? null : cookie.getValue();
    }

    private void writeBrowserCookie(HttpServletResponse response, String browserId) {
        SsoProperties.BrowserCookie cfg = ssoProperties.getBrowserCookie();
        ResponseCookie cookie = ResponseCookie.from(cfg.getName(), browserId)
                .httpOnly(true)
                .secure(cfg.isSecure())
                .path(COOKIE_PATH)
                .maxAge(cfg.getTtl())
                .sameSite(cfg.getSameSite())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
