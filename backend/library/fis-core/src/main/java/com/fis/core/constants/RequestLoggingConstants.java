package com.fis.core.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 29/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RequestLoggingConstants {
    
    public static final String REQUEST_ID_ATTRIBUTE = "requestId";
    public static final String START_TIME_ATTRIBUTE = "startTime";

    /*
     * Khoá MDC cho log JSON theo chuẩn liên danh (sheet dùng chung, tab gid=0 dòng 23).
     * Tên khoá CỐ Ý dùng snake_case đúng như mẫu của sheet — logback ghi thẳng khoá MDC ra field
     * JSON, đổi sang camelCase là lệch mẫu và hệ log tập trung không nhận ra field.
     *
     * TRACE_ID mang CÙNG giá trị với REQUEST_ID_ATTRIBUTE (UUID). Giữ cả 2 khoá thay vì đổi tên:
     * 9 file logback.xml và các pattern console đang tham chiếu %X{requestId}, đổi tên là mất
     * requestId trong log mà không có lỗi biên dịch nào báo.
     */
    public static final String TRACE_ID = "traceId";
    public static final String SPAN_ID = "spanId";
    public static final String HTTP_METHOD = "http_method";
    public static final String REQUEST_URI = "request_uri";
    public static final String CLIENT_IP = "client_ip";
    public static final String USER_AGENT = "user_agent";
    public static final String USER_ID = "user_id";
    public static final String ACTOR = "actor";
}
