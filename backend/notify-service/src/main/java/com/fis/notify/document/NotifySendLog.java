package com.fis.notify.document;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Một lượt gửi thông báo tới MỘT người nhận trên MỘT kênh.
 *
 * <p><b>Độ hạt là (sự kiện × kênh × người nhận), không phải (sự kiện).</b> Một
 * {@code NotifyRequest} có 3 người nhận trên 2 kênh sinh 6 dòng. Gộp lại thành 1 dòng thì khi
 * 1/3 email bị bounce sẽ không biết là ai — mà "gửi được cho ai" là câu hỏi đầu tiên của người
 * vận hành khi có khiếu nại.
 *
 * <p><b>Vì sao ở Mongo chứ không Oracle:</b> {@link #renderedBody} là nội dung đã render (có thể
 * vài KB HTML) và {@link #providerResponse} là response thô của bên thứ 3 — ghi vào Oracle là
 * CLOB, và lượng ghi tỉ lệ với số thông báo phát ra. Cùng lý do với {@code http_exchange_log}.
 *
 * <p><b>Nối với log HTTP thô qua {@link #requestId} — KHÔNG tự động.</b> Lượt gọi SMS đi qua
 * RestClient có {@code LogbookClientHttpRequestInterceptor} nên HTTP thô nằm ở
 * {@code http_exchange_log} (origin=CLIENT). Nhưng {@code requestId} của dòng HTTP đó lấy từ
 * header {@code X-Request-Id} của chính request đi ra, và KHÔNG có gì tự gắn header đó — thread
 * listener Rabbit không có servlet request để kế thừa. Muốn join được thì
 * {@code ITG_ENDPOINT.HEADER_TEMPLATE} phải khai {@code "X-Request-Id": "${input.requestId}"};
 * xem {@code SmsNotifySender}.
 *
 * <p>Kênh EMAIL (Graph SDK) và WEB (ghi Mongo) KHÔNG đi qua RestClient nên không có dòng HTTP đối
 * ứng — đó là bình thường, không phải mất log.
 *
 * <p>KHÔNG đặt {@code expireAfterSeconds} ở {@code @CompoundIndex}: Mongo im lặng bỏ qua TTL trên
 * index nhiều field. TTL nằm ở index đơn field {@code createdAt}, tạo bởi
 * {@code NotifySendLogRetentionConfig}.
 *
 * @since 2026-09-10
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = NotifySendLog.COLLECTION)
// Màn tra log mặc định: lọc theo trạng thái + thời gian giảm dần.
@CompoundIndex(name = "ix_send_status_time", def = "{'status': 1, 'createdAt': -1}")
// Tra "sự kiện này đã gửi cho ai": event + kênh + thời gian.
@CompoundIndex(name = "ix_send_event_channel", def = "{'eventCode': 1, 'channelCode': 1, 'createdAt': -1}")
// Tra theo người nhận — dùng cả cho hộp thư kênh WEB.
@CompoundIndex(name = "ix_send_recipient", def = "{'recipient': 1, 'createdAt': -1}")
// Job gửi lại: lấy dòng RETRYING đã tới hạn.
@CompoundIndex(name = "ix_send_retry_due", def = "{'status': 1, 'nextRetryAt': 1}")
public class NotifySendLog {

    public static final String COLLECTION = "notify_send_log";

    @Id
    private String id;

    // region Khoá nghiệp vụ

    /** Mã sự kiện bên gửi truyền vào ({@code NotifyRequest.eventCode}). */
    @Field("eventCode")
    private String eventCode;

    @Field("orgUnitCode")
    private String orgUnitCode;

    @Field("moduleCode")
    private String moduleCode;

    /** EMAIL / SMS / WEB / MOBILE. */
    @Field("channelCode")
    private String channelCode;

    /** Id template đã dùng. {@code null} khi status = NO_TEMPLATE. */
    @Field("templateId")
    private Long templateId;

    /** Đường gửi cụ thể — mã ITG_ENDPOINT với SMS, {@code null} với kênh chỉ có một đường. */
    @Field("senderCode")
    private String senderCode;

    // endregion

    // region Người nhận

    /** Địa chỉ/định danh đã dùng để gửi: email, số điện thoại, hoặc username. */
    @Field("recipient")
    private String recipient;

    /** USERNAME / USERCODE / PHONE / EMAIL — cách hiểu {@link #recipient}. */
    @Field("recipientType")
    private String recipientType;

    // endregion

    // region Nội dung đã render

    @Field("renderedTitle")
    private String renderedTitle;

    @Field("renderedBody")
    private String renderedBody;

    /**
     * HTML hoặc TEXT — loại nội dung của {@link #renderedBody}.
     *
     * <p>PHẢI lưu, không suy lại từ template: template có thể đã bị sửa sau khi thông báo được
     * gửi. Màn hộp thư cần biết body là HTML hay text để hiển thị đúng — đoán sai là hoặc hiện ra
     * thẻ HTML thô, hoặc render text như HTML.
     */
    @Field("contentType")
    private String contentType;

    /**
     * Đường dẫn mở màn nghiệp vụ khi bấm thông báo — bản ĐÃ RENDER của {@code NTF_TEMPLATE.LINK_TEMPLATE}
     * (hoặc {@code NotifyRequest.links[kênh]}), đã qua {@code NotifyLinkPolicy}. {@code null} = không có.
     *
     * <p>Lưu bản render, không render lại lúc đọc: template có thể đã sửa sau khi gửi, giống
     * {@link #contentType}.
     */
    @Field("link")
    private String link;

    /** Biến đã dùng để render — cần khi phải dựng lại đúng nội dung đã gửi. */
    @Field("variables")
    private Map<String, Object> variables;

    /**
     * {@code NotifyRequest.extra} — MOBILE chuyển tiếp vào {@code data} của FCM, nên gửi lại cần đủ.
     * Dòng ghi trước 14/10/2026 không có trường này.
     */
    @Field("extra")
    private Map<String, Object> extra;

    // endregion

    // region Kết quả

    /** Xem {@code NotifySendStatus}. Lưu chuỗi để thêm trạng thái mới không phải migrate. */
    @Indexed(name = "ix_send_status")
    @Field("status")
    private String status;

    /** Lý do đọc được của người vận hành khi status khác SENT. */
    @Field("errorMessage")
    private String errorMessage;

    /** Response thô của bên thứ 3 (SMS gateway / FCM) để đối soát. */
    @Field("providerResponse")
    private String providerResponse;

    /**
     * Số lượt notify đã gọi bộ gửi cho dòng này (lần đầu + các lần gửi lại). 1 = mới gửi một lượt.
     * SMS: mỗi lượt có thể đã thử nhanh nhiều lần ở fis-integration (ITG_ENDPOINT.RETRY) — không đếm ở đây.
     */
    @Field("attemptCount")
    private Integer attemptCount;

    /** Số lượt tối đa (1 + RETRY_NUMBER của template lúc gửi). Bấm "Gửi lại" tay cộng thêm 1 lượt. */
    @Field("maxAttempts")
    private Integer maxAttempts;

    /** Khoảng giữa 2 lượt gửi lại (giây) — chụp từ template lúc gửi lần đầu. */
    @Field("retryIntervalSec")
    private Integer retryIntervalSec;

    /** Mốc gửi lại kế tiếp khi status = RETRYING; {@code null} ở mọi trạng thái khác. */
    @Field("nextRetryAt")
    private Instant nextRetryAt;

    /** Mốc lượt gửi gần nhất (lần đầu = createdAt). */
    @Field("lastAttemptAt")
    private Instant lastAttemptAt;

    /** Ai bấm "Gửi lại" cho lượt gần nhất; {@code null} = lượt tự động (lần đầu hoặc job). */
    @Field("lastAttemptBy")
    private String lastAttemptBy;

    /** Kết quả từng lượt TRƯỚC lượt hiện tại, cũ trước — để biết lần trước lỗi gì. */
    @Field("attemptHistory")
    private List<Attempt> attemptHistory;

    /** Một lượt gửi đã qua. {@code by} = {@code null} khi tự động, username khi bấm "Gửi lại". */
    public record Attempt(Instant at, String status, String errorMessage, String by) {
    }

    // endregion

    // region Truy vết

    /** Nối sang {@code http_exchange_log.requestId} — xem javadoc lớp. */
    @Indexed(name = "ix_send_request_id")
    @Field("requestId")
    private String requestId;

    /** {@code NotifyRequest.correlationId} do bên gửi truyền — nối về nghiệp vụ gốc. */
    @Indexed(name = "ix_send_correlation_id")
    @Field("correlationId")
    private String correlationId;

    /** Mốc TTL — index đơn field, đặt ở {@code NotifySendLogRetentionConfig}. */
    @Field("createdAt")
    private Instant createdAt;

    /** Mốc người nhận đã đọc — CHỈ kênh WEB. {@code null} = chưa đọc. */
    @Field("readAt")
    private Instant readAt;

    // endregion
}
