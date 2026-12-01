package com.business.common.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.business.common.model.request.NotificationFilter;
import com.business.common.model.request.NotifyRequest;
import com.business.common.model.request.TestSendNotificationRequest;
import com.business.common.model.response.NotificationResponse;

/**
 * @author Phuc Vu Minh
 * @since 30/09/2025
 */
public interface NotificationService {
    
    /**
     * Send notification by event + channel with variables.
     *
     * <p>Flow: lookup template (ACTIVE) → merge variables → render title/body →
     * build message → ensure queue exists → publish to RabbitMQ.</p>
     *
     * @param req input containing eventCode, channelCode, recipients and variables
     * @throws IllegalArgumentException when event/channel/template is not found or inactive
     */
    void send(NotifyRequest req);
    PageableResponse<NotificationResponse> findAll(SearchRequest<NotificationFilter> request);
    Long getUnreadCount(NotificationFilter request);
    void markAsRead(Long id);
    void sendTestNotification(TestSendNotificationRequest request);
}
