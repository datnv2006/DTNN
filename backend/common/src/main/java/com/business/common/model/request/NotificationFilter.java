package com.business.common.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class NotificationFilter {
    // new | all
    private String filter;
    private String recipientType;
    private String recipientId;
    private Long channelId;
}


