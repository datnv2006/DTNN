package com.fis.notify.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Template NỘI DUNG thông báo, khoá theo 4 trục: đơn vị × module × kênh × sự kiện.
 *
 * <p><b>"Đơn vị" ở đây là đơn vị TỔ CHỨC</b> (FPT / VIETTEL / EVN…), không phải nhà cung cấp kênh gửi
 * (hanx chốt 2026-09-07). Cùng một sự kiện, hai đơn vị có nội dung khác nhau (khác chữ ký, khác cách
 * gọi tên). "Cách gửi" nằm ở {@link #senderCode} — không có bảng provider riêng.</p>
 *
 * <p>3 danh mục mã ({@code ORG_UNIT_CODE}, {@code MODULE_CODE}, {@code CHANNEL_CODE}) lưu trong
 * {@code AP_DOMAIN} với {@code TYPE} = {@code NOTIFY_ORG_UNIT} / {@code NOTIFY_MODULE} /
 * {@code NOTIFY_CHANNEL} — danh mục "mềm", KHÔNG FK cứng (xem CLAUDE.md §15). Nhờ vậy thêm đơn vị
 * mới không cần deploy.</p>
 *
 * <p><b>Đây là bảng Oracle DUY NHẤT của notify-service.</b> Log gửi, hộp thư và device token nằm ở
 * MongoDB. Bản đầu tách đôi thành {@code NTF_TEMPLATE} + bảng provider; rút gọn 2026-09-07 vì mọi
 * cột của bảng provider đều đã có chỗ khác — xem {@link #senderCode}.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "NTF_TEMPLATE")
@AllArgsConstructor
@NoArgsConstructor
public class NtfTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_NTF_TEMPLATE")
    @SequenceGenerator(sequenceName = "SEQ_NTF_TEMPLATE", name = "SEQ_NTF_TEMPLATE", allocationSize = 1)
    @Column(name = "NTF_TEMPLATE_ID")
    private Long id;

    /** Mã đơn vị tổ chức — AP_DOMAIN TYPE='NOTIFY_ORG_UNIT'. */
    @Column(name = "ORG_UNIT_CODE", length = 50, nullable = false)
    private String orgUnitCode;

    /** Mã phân hệ nghiệp vụ — AP_DOMAIN TYPE='NOTIFY_MODULE' (IMPORT/EXPORT/QUALITY/REPORT…). */
    @Column(name = "MODULE_CODE", length = 50, nullable = false)
    private String moduleCode;

    /** Kênh gửi — AP_DOMAIN TYPE='NOTIFY_CHANNEL' (EMAIL/SMS/WEB/MOBILE). */
    @Column(name = "CHANNEL_CODE", length = 20, nullable = false)
    private String channelCode;

    /** Mã sự kiện nghiệp vụ, khớp {@code NotifyRequest.eventCode} do bên gửi truyền vào. */
    @Column(name = "EVENT_CODE", length = 100, nullable = false)
    private String eventCode;

    /**
     * Đường gửi cụ thể. {@code NULL} = dùng đường mặc định của kênh.
     *
     * <p>Ý nghĩa phụ thuộc {@link #channelCode}:</p>
     * <ul>
     *   <li>{@code SMS} → là {@code ITG_ENDPOINT.CODE} (vd {@code FAKE_FPT_SMS}). Danh sách endpoint
     *       nào là gateway SMS khai ở {@code AP_DOMAIN TYPE='NOTIFY_SMS_ENDPOINT'};
     *       {@code NULL} = lấy {@code notify.sms.default-endpoint} trong backend.yml</li>
     *   <li>{@code EMAIL} / {@code WEB} / {@code MOBILE} → mỗi kênh chỉ có ĐÚNG MỘT đường gửi
     *       (Microsoft Graph / SSE / FCM), cấu hình ở {@code backend.yml} + env, nên trường này
     *       để {@code NULL}</li>
     * </ul>
     *
     * <p><b>Không có bảng provider riêng</b> (hanx rút gọn 2026-09-07): với SMS thì
     * {@code ITG_ENDPOINT} đã chính là bảng provider và đã có CRUD sẵn
     * ({@code /integration/endpoints}); với 3 kênh còn lại không có gì để chọn. Bộ gửi
     * ({@code NotifySenderRegistry}) phân nhánh theo {@link #channelCode}.</p>
     */
    @Column(name = "SENDER_CODE", length = 100)
    private String senderCode;

    /** Tiêu đề / subject. Cú pháp FreeMarker {@code ${var}}. */
    @Column(name = "TITLE_TEMPLATE", length = 1000)
    private String titleTemplate;

    /** Nội dung. Cú pháp FreeMarker. HTML hay text tuỳ {@link #contentType}. */
    @Lob
    @Column(name = "BODY_TEMPLATE")
    private String bodyTemplate;

    /**
     * Đường dẫn mở màn nghiệp vụ khi bấm thông báo. Cú pháp FreeMarker. Template đã theo kênh nên luật
     * cũng theo kênh nhưng CẢ HAI đều là đường dẫn tương đối {@code /...}; domain (WEB) / scheme (MOBILE)
     * do {@code NTF_CLIENT_APP.BASE_URL} ghép lúc gửi — xem {@code NotifyLinkPolicy}. {@code NULL} = thông báo không bấm mở được.
     */
    @Column(name = "LINK_TEMPLATE", length = 1000)
    private String linkTemplate;

    /** HTML hoặc TEXT. */
    @Column(name = "CONTENT_TYPE", length = 10)
    private String contentType;

    /**
     * Số lần GỬI LẠI tối đa sau lần đầu, chỉ khi lỗi tạm thời. 0 = không gửi lại; NULL = 3.
     * Xem {@code NotifyRetryPolicy}.
     */
    @Column(name = "RETRY_NUMBER", length = 2)
    private Integer retryNumber;

    /** Khoảng cách CỐ ĐỊNH (giây) giữa 2 lần gửi lại tự động. NULL = 60. */
    @Column(name = "RETRY_INTERVAL_SEC", length = 6)
    private Integer retryIntervalSec;

    /**
     * JSON biến mẫu, phục vụ màn xem trước ({@code POST /notify-template/preview}) — người cấu hình
     * thấy ngay nội dung render ra mà không phải chờ có event thật.
     */
    @Lob
    @Column(name = "SAMPLE_VARIABLES")
    private String sampleVariables;

    /** 1 = đang dùng, 0 = ngừng (soft delete theo luật danh mục — không xoá cứng). */
    @Column(name = "STATUS", length = 1)
    private Integer status;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
