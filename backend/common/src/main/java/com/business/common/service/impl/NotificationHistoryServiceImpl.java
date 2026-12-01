package com.business.common.service.impl;

import com.fis.data.service.impl.BaseServiceImpl;
import com.business.common.entity.NotificationHistory;
import com.business.common.repository.NotificationHistoryRepository;
import com.business.common.service.NotificationHistoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Phuc Vu Minh
 * @since 30/10/2025
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class NotificationHistoryServiceImpl extends BaseServiceImpl<NotificationHistory, Long, NotificationHistoryRepository> implements NotificationHistoryService {
    
    @Async
    @Override
    public void saveAsync(NotificationHistory entity) {
        // Đã nằm trong transaction của saveAsync (@Transactional cấp class) - gọi repo thẳng, không self-invoke.
        repo.save(entity);
    }
    
    @Async
    @Override
    public void saveAllAsync(Iterable<NotificationHistory> entities) {
        repo.saveAll(entities);
    }
}
