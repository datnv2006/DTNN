package com.business.common.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author Phuc Vu Minh
 * @since 29/10/2025
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotifyTemplate {
    
    private Long id;
    private Long eventId;
    private String eventCode;
    private Long channelId;
    private String channelCode;
    private Integer retryNumber;
    private String title;
    private String body;
    private String data;
}
