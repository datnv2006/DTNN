package com.business.common.service;

import com.fis.data.service.BaseService;
import com.business.common.entity.NotificationHistory;

/**
 * @author Phuc Vu Minh
 * @since 30/10/2025
 */
public interface NotificationHistoryService extends BaseService<NotificationHistory, Long> {

    void saveAsync(NotificationHistory entity);
    
    void saveAllAsync(Iterable<NotificationHistory> entities);
}
