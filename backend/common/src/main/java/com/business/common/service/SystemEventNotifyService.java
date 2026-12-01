package com.business.common.service;

import com.fis.data.service.BaseService;
import com.business.common.entity.SystemEventNotify;

/**
 * @author Phuc Vu Minh
 * @since 05/11/2025
 */
public interface SystemEventNotifyService extends BaseService<SystemEventNotify, Long> {
    
    void saveAsync(SystemEventNotify entity);
    
    void saveAllAsync(Iterable<SystemEventNotify> entities);
}
