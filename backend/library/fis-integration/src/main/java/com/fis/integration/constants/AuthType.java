package com.fis.integration.constants;

/**
 * Kiểu xác thực khi gọi hệ thống bên thứ 3.
 *
 * @author system
 * @since 2026-07-16
 */
public enum AuthType {

    /** Không xác thực. */
    NONE,

    /** HTTP Basic (authUsername + credential = password). */
    BASIC,

    /** Bearer token (credential = token). */
    BEARER,

    /** API key đặt trong header (apiKeyHeader = tên header, credential = giá trị key). */
    API_KEY;

    /**
     * Phân giải an toàn từ chuỗi (null/không hợp lệ → {@link #NONE}).
     *
     * @param value chuỗi kiểu auth (không phân biệt hoa thường)
     * @return {@link AuthType} tương ứng, mặc định {@link #NONE}
     */
    public static AuthType fromString(String value) {
        if (value == null || value.isBlank()) {
            return NONE;
        }
        try {
            return AuthType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return NONE;
        }
    }
}
