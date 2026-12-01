package com.business.common.dto;

/**
 * Kết quả nội bộ của bước dựng URL đăng nhập: URL authorize của Keycloak + mã trình duyệt để controller ghim vào
 * @author system
 */
public record SsoLoginTicket(String redirectUrl, String browserId) {
}
