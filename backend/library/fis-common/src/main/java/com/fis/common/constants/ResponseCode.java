package com.fis.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ResponseCode {
    
    public static final String OK = "200";
    public static final String CREATED = "201";
    public static final String ACCEPTED = "202";
    public static final String NON_AUTHORITATIVE_INFORMATION = "203";
    public static final String NO_CONTENT = "204";
    public static final String RESET_CONTENT = "205";
    public static final String BAD_REQUEST = "400";
    public static final String UNAUTHORIZED = "401";
    public static final String PAYMENT_REQUIRED = "402";
    public static final String FORBIDDEN = "403";
    public static final String NOT_FOUND = "404";
    public static final String METHOD_NOT_ALLOWED = "405";
    public static final String NOT_ACCEPTABLE = "406";
    public static final String PROXY_AUTHENTICATION_REQUIRED = "407";
    public static final String REQUEST_TIMEOUT = "408";
    public static final String CONFLICT = "409";
    public static final String INTERNAL_SERVER_ERROR = "500";
    public static final String BAD_GATEWAY = "502";
    public static final String SERVICE_UNAVAILABLE = "503";
    public static final String GATEWAY_TIMEOUT = "504";
}
