package com.fis.approval.sim;

import java.io.Serial;
import org.springframework.http.HttpStatus;

/**
 * Lỗi của luồng ký số SIM mang sẵn mã HTTP (403 sai người ký, 409 trạng thái/văn bản không khớp, 502 sign-service lỗi…).
 * {@code GlobalExceptionHandler} của fis-core chỉ biết 400/401/404/500 nên {@link SimSignExceptionAdvice} đỡ riêng loại
 * này và dịch {@code messageKey} (messages/approval) ra câu tiếng Việt an toàn để hiện cho người dùng — không chứa
 * token, PIN, nội dung tệp.
 */
public class SimSignException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final transient HttpStatus status;
    private final String code;
    private final String messageKey;
    private final transient Object[] args;

    public SimSignException(HttpStatus status, String code, String messageKey, Object... args) {
        super(messageKey);
        this.status = status;
        this.code = code;
        this.messageKey = messageKey;
        this.args = args;
    }

    public HttpStatus status() {
        return status;
    }

    /** Mã ổn định cho FE rẽ nhánh, vd {@code SIM_NOT_COMPLETED}. */
    public String code() {
        return code;
    }

    public String messageKey() {
        return messageKey;
    }

    public Object[] args() {
        return args;
    }
}
