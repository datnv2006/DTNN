package com.fis.feed.model;

import java.io.Serial;

/**
 * Cấu hình/tên định danh không hợp lệ. Mang {@code messageKey} + {@code args} để tầng API dịch sang i18n
 * (library không giữ file message); tầng đọc/đẩy chỉ log.
 */
public class FeedConfigException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String messageKey;
    private final transient Object[] args;

    public FeedConfigException(String messageKey, Object... args) {
        super(messageKey + (args == null || args.length == 0 ? "" : " " + java.util.Arrays.toString(args)));
        this.messageKey = messageKey;
        this.args = args == null ? new Object[0] : args;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public Object[] getArgs() {
        return args;
    }
}
