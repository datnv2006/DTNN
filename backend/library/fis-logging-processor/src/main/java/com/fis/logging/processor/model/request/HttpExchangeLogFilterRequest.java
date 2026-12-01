package com.fis.logging.processor.model.request;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * Điều kiện tìm log lượt gọi HTTP. Field nào null/rỗng thì bỏ qua, không đưa vào query.
 *
 * @author system
 * @since 2026-08-11
 */
@Data
public class HttpExchangeLogFilterRequest {

    /**
     * Chiều gọi: {@code SERVER} (có người gọi vào service) / {@code CLIENT} (service gọi ra ngoài).
     * Khớp {@code HttpExchangeLog.Origin}.
     */
    private String origin;

    /** Service ghi log, khớp CHÍNH XÁC (vd {@code import-service}). */
    private String appName;

    /** Host, khớp CHÍNH XÁC. `SERVER` = host được gọi vào; `CLIENT` = host đích bên ngoài. */
    private String host;

    /** Port, khớp chính xác. */
    private Integer port;

    /** Đường dẫn — khớp CHỨA, không phân biệt hoa thường (vd `plan` khớp `/api/plan/search`). */
    private String path;

    /** Method HTTP, khớp chính xác không phân biệt hoa thường. */
    private String method;

    /** HTTP status, khớp chính xác (vd 500). */
    private Integer status;

    /** Lọc nhóm status: {@code true} = chỉ lấy lượt lỗi (status >= 400 hoặc có `error`). */
    private Boolean errorOnly;

    /** Mã request nghiệp vụ, khớp chính xác. */
    private String requestId;

    /** Thời gian bắt đầu — từ (bao gồm). */
    private LocalDateTime startedAtFrom;

    /** Thời gian bắt đầu — đến (bao gồm). Mốc chẵn giây (`...T23:59:59`) bao trọn cả giây đó. */
    private LocalDateTime startedAtTo;

    /** Chỉ lấy lượt gọi chậm hơn ngưỡng này (ms) — tìm điểm nghẽn. */
    private Long minDurationMs;
}
