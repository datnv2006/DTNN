package com.fis.logging.processor.model.response;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Bản ghi log HTTP ĐẦY ĐỦ — có headers và body của cả request lẫn response.
 *
 * <p>Một bản ghi = MỘT lượt gọi HTTP hoàn chỉnh, chứa CẢ chiều request và chiều response
 * ({@code requestHeaders}/{@code requestBody} + {@code responseHeaders}/{@code responseBody} +
 * {@code status} + {@code durationMs}). KHÔNG tách request và response thành 2 bản ghi.
 *
 * <p>Nhiều bản ghi có cùng {@code requestId} nghĩa là một request nghiệp vụ gồm nhiều LƯỢT GỌI:
 * 1 lượt đi vào ({@code origin=SERVER}) + N lượt service gọi ra ngoài ({@code origin=CLIENT}).
 *
 * @author system
 * @since 2026-08-11
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class HttpExchangeLogDetailRes {

    private String id;
    private String origin;
    private String requestId;
    private String appName;
    private String hostName;
    private String hostIp;
    private String username;
    private String tenantId;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private Long durationMs;
    private String remoteAddr;
    private String method;
    private String scheme;
    private String host;
    private Integer port;
    private String path;
    private String query;
    private String targetService;
    private Integer status;

    // --- chiều REQUEST ---
    private String requestHeaders;
    private String requestBody;

    // --- chiều RESPONSE ---
    private String responseHeaders;
    private String responseBody;

    /** Lỗi khi gọi ra ngoài; null khi thành công. */
    private String error;
}
