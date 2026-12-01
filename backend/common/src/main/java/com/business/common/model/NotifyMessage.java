package com.business.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * @author Phuc Vu Minh
 * @since 30/09/2025
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotifyMessage implements Serializable {
    
    @Serial
    private static final long serialVersionUID = 6812975076842897995L;
    
    /**
     * Business event code (from {@code res_event.code}).
     */
    private String eventCode;
    
    /**
     * Delivery channel code (from {@code res_channel.code}), e.g. EMAIL/SMS/PUSH.
     */
    private String channelCode;
    
    /**
     * Resolved recipients for the channel (email/phone/userId/device token...).
     */
    private List<String> recipients;
    
    /**
     * Rendered title/subject after variable substitution.
     */
    private String title;
    
    /**
     * Rendered body/content after variable substitution.
     */
    private String body;
    
    /**
     * Additional data that the worker may need (headers, attachments metadata, etc.).
     * Kept as-is; the meaning is channel-specific.
     */
    // transient: Map không Serializable; payload chỉ đi qua JSON (Jackson dùng getter/setter) nên không mất dữ liệu.
    @EqualsAndHashCode.Include
    private transient Map<String, Object> data;
    
    /**
     * Suggested maximum retry attempts derived from the template
     * (parsed from {@code res_event_notify_template.retry_number}). Optional.
     */
    private Integer retry;
    
    /**
     * Correlation ID for tracing; propagated from the request.
     */
    private String correlationId;
    
    /**
     * Tenant identifier for multi-tenant routing and auditing.
     */
    private String tenantId;
}
