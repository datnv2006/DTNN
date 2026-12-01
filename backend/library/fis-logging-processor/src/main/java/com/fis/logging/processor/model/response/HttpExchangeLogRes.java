package com.fis.logging.processor.model.response;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Bản ghi log HTTP cho màn DANH SÁCH — CỐ Ý không có headers/body.
 *
 * <p>Body bị cắt ở 4000 ký tự nhưng vẫn là 4000 × số dòng: trang 20 dòng có thể ~160 KB chỉ để hiển
 * thị một bảng. Muốn xem headers/body thì gọi API chi tiết theo {@code requestId}.
 *
 * @author system
 * @since 2026-08-11
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class HttpExchangeLogRes {

    /** = correlationId của Logbook, duy nhất theo từng lượt gọi. */
    private String id;

    /** SERVER = có người gọi vào service; CLIENT = service gọi ra ngoài. */
    private String origin;

    /** Mã request nghiệp vụ — nhiều lượt gọi có thể dùng chung. */
    private String requestId;

    private String appName;
    private String method;
    private String scheme;
    private String host;
    private Integer port;
    private String path;
    private String query;
    private Integer status;
    private Long durationMs;
    private String username;
    private String remoteAddr;
    private String targetService;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;

    /** Có lỗi khi gọi ra ngoài hay không — nội dung lỗi xem ở API chi tiết. */
    private Boolean hasError;
}
