package com.business.common.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class TestSendNotificationRequest {
    private String username;
    private String title;
    private String body;
    private Map<String, Object> payload;
}


