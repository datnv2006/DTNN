package com.fis.notify.model.request;

import java.time.Instant;

import lombok.Data;

/**
 * Điều kiện lọc màn "log gửi thông báo". Mọi trường đều TUỲ CHỌN — null/rỗng = không lọc theo
 * trường đó.
 *
 * <p>10 điều kiện tuỳ chọn là lý do phần tra cứu dùng {@code MongoTemplate} + {@code Criteria}
 * thay vì derived query của repository.
 *
 * @since 2026-09-10
 */
@Data
public class NotifySendLogFilterRequest {

    private String eventCode;
    private String orgUnitCode;
    private String moduleCode;
    private String channelCode;

    /** Khớp CHÍNH XÁC — người vận hành dán địa chỉ/số/username từ khiếu nại vào. */
    private String recipient;

    /** Xem {@code NotifySendStatus}. */
    private String status;

    /**
     * {@code true} = chỉ lấy lượt KHÔNG thành công (mọi trạng thái khác {@code SENT}).
     *
     * <p>Tách khỏi {@link #status} có chủ đích: câu hỏi thường gặp là "có gì không gửi được
     * không", mà trả lời nó bằng {@code status} thì phải chọn lần lượt 5 trạng thái lỗi.
     */
    private Boolean errorOnly;

    private String correlationId;

    /** Nối sang {@code http_exchange_log} — xem javadoc {@code NotifySendLog}. */
    private String requestId;

    /** Tìm CHỨA, không phân biệt hoa thường, trên tiêu đề và nội dung đã render. */
    private String keyword;

    private Instant createdFrom;
    private Instant createdTo;
}
