package com.fis.integration.exception;

import lombok.Getter;

/**
 * Lỗi trong quá trình gọi/điều phối tích hợp bên thứ 3.
 *
 * @author system
 * @since 2026-07-16
 */
@Getter
public class IntegrationException extends RuntimeException {

    /** Mã lỗi ngắn gọn để phía gọi phân nhánh (vd CONFIG_NOT_FOUND, CALL_FAILED). */
    private final String code;

    public IntegrationException(String code, String message) {
        super(message);
        this.code = code;
    }

    public IntegrationException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }
}
