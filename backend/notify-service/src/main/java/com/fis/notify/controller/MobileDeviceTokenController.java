package com.fis.notify.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fis.core.http.ResponseBuilder;
import com.fis.notify.document.NotifyDeviceToken;
import com.fis.notify.service.MobileDeviceTokenService;
import com.fis.security.util.SecurityUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * App di động đăng ký / gỡ thiết bị nhận push kênh MOBILE. URL cuối:
 * {@code /notify/api/inbox/device-tokens}.
 *
 * <p>Như {@link InboxController}: người sở hữu token LUÔN lấy từ token đăng nhập, không bao giờ
 * từ body — không thì ai cũng gắn được máy mình vào thông báo của người khác.
 *
 * @since 2026-10-12
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/inbox/device-tokens")
@Tag(name = "MobileDeviceTokenController", description = "Thiết bị nhận push kênh MOBILE (FCM)")
public class MobileDeviceTokenController {

    private final MobileDeviceTokenService service;

    /**
     * Đăng ký chỉ cần {@code token} + {@code appCode}; {@code platform} tuỳ chọn (chỉ để tra cứu).
     * Gỡ thiết bị chỉ cần {@code token}.
     */
    public record DeviceTokenRequest(String token, String appCode, String platform) {
    }

    @Operation(summary = "Đăng ký thiết bị",
            description = "App gọi sau khi đăng nhập và MỖI LẦN FCM cấp token mới, kèm appCode đã khai ở "
                    + "NTF_CLIENT_APP (app MOBILE đang dùng, không thì 400). Token đã gắn người khác thì "
                    + "chuyển sang người đang đăng nhập.")
    @PostMapping
    public ResponseEntity<Object> register(@RequestBody DeviceTokenRequest request) {
        String username = SecurityUtils.getUsername();
        if (!StringUtils.hasText(username)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            NotifyDeviceToken saved = service.register(username, request.token(), request.platform(),
                    request.appCode());
            return ResponseBuilder.ok(Map.of("id", saved.getId(), "username", saved.getUsername()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @Operation(summary = "Gỡ thiết bị", description = "Gọi khi đăng xuất. Chỉ gỡ được token của chính mình.")
    @DeleteMapping
    public ResponseEntity<Object> unregister(@RequestBody DeviceTokenRequest request) {
        String username = SecurityUtils.getUsername();
        if (!StringUtils.hasText(username)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseBuilder.ok(Map.of("removed", service.unregister(username, request.token())));
    }
}
