package com.business.common.model.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Ba khoá {@code rabbitConnection} / {@code rabbitExchange} / {@code rabbitRoutingKey} đã bỏ (từ 2026-10-13 thông báo
 * luôn đi qua Kafka topic {@code dtnn.notify.outbound-event}); client cũ còn gửi thì bị bỏ qua, không lỗi parse.
 *
 * @author Phuc Vu Minh
 * @since 30/09/2025
 */
@JsonIgnoreProperties({"rabbitConnection", "rabbitExchange", "rabbitRoutingKey"})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotifyRequest implements Serializable {
    
    @Serial
    private static final long serialVersionUID = -8792567864339089367L;
    
    /**
     * Business event code, e.g. {@code E_TASK_TRANSFER_ORDER_ACCEPT}.
     * Must exist in {@code res_event.code} and be ACTIVE.
     */
    private String eventCode;
    
    /**
     * Delivery channels, e.g. [EMAIL, SMS, PUSH].
     */
    private List<String> channelCodes;
    
    /**
     * Recipients list; interpretation depends on {@link #recipientType}.
     * <ul>
     *   <li>EMAIL → email addresses</li>
     *   <li>PHONE → phone numbers</li>
     *   <li>USERNAME → system usernames</li>
     *   <li>USERCODE → employee/customer codes</li>
     * </ul>
     */
    private List<String> recipients;
    
    /**
     * Type of identifiers in {@link #recipients}.
     * Default: {@code USERNAME}.
     */
    @Builder.Default
    private RecipientType recipientType = RecipientType.USERNAME;
    
    /**
     * Target group of recipients — distinguishes between employees and customers.
     * Default: {@code EMPLOYEE}.
     */
    @Builder.Default
    private TargetGroup targetGroup = TargetGroup.EMPLOYEE;
    
    /**
     * Variables used to render the template title/body via {@code ${key}} placeholders.
     * Values here override defaults declared in template {@code data} JSON.
     */
    // transient: Map không Serializable; payload chỉ đi qua JSON (Jackson dùng getter/setter) nên không mất dữ liệu.
    @EqualsAndHashCode.Include
    private transient Map<String, Object> variables;
    
    /**
     * Extra data forwarded to the channel worker unchanged.
     * Typical use: headers, attachments metadata, priority flags, etc.
     */
    // transient: Map không Serializable; payload chỉ đi qua JSON (Jackson dùng getter/setter) nên không mất dữ liệu.
    @EqualsAndHashCode.Include
    private transient Map<String, Object> extra;
    
    /**
     * Đường dẫn mở màn nghiệp vụ khi người nhận bấm thông báo, theo kênh: khoá = mã kênh
     * ({@code WEB}, {@code MOBILE}), giá trị = đường dẫn của kênh đó.
     * <ul>
     *   <li>{@code WEB}: đường dẫn TƯƠNG ĐỐI cùng domain, bắt đầu {@code /}
     *       (vd {@code /document-dynamic/import/123}). Không nhận {@code http(s)://}, {@code //}.</li>
     *   <li>{@code MOBILE}: deep link {@code <scheme>://...}, scheme do notify-service cấu hình.</li>
     * </ul>
     * Ghi đè {@code NTF_TEMPLATE.LINK_TEMPLATE} của kênh tương ứng. Bỏ trống = dùng template.
     * Link sai luật bị bỏ (thông báo vẫn gửi, chỉ không bấm mở được).
     * <p>Kiểu giá trị là {@code Object} CÓ CHỦ ĐÍCH: đối tác gửi sai hình dạng (vd giá trị là object) mà khai
     * {@code String} thì Jackson vỡ khi đọc message ⇒ mất CẢ thông báo. Giá trị không phải chuỗi bị bỏ ở notify-service.
     */
    // transient: Map không Serializable; payload chỉ đi qua JSON (Jackson dùng getter/setter) nên không mất dữ liệu.
    @EqualsAndHashCode.Include
    private transient Map<String, Object> links;

    /**
     * Correlation ID for cross-service tracing (e.g. logs, distributed tracing).
     */
    private String correlationId;
    
    /**
     * Tenant identifier for multi-tenant scenarios; optional.
     */
    private String tenantId;
    
    /**
     * Timestamp marking when the notification is created/sent.
     * <p>Automatically set by the system if not provided.</p>
     */
    private LocalDateTime sentAt;
    
    /**
     * Enumeration of recipient identifier types.
     */
    public enum RecipientType {
        USERNAME,
        USERCODE,
        PHONE,
        EMAIL,
        USER_ID // Not used in notification flow
    }
    
    /**
     * Enumeration for recipient target group.
     */
    public enum TargetGroup {
        EMPLOYEE,
        CUSTOMER
    }
}
