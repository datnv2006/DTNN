package com.business.common.service.impl;

import com.fis.data.service.impl.BaseServiceImpl;
import com.business.common.entity.SystemEventNotify;
import com.business.common.repository.SystemEventNotifyRepository;
import com.business.common.service.SystemEventNotifyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Phuc Vu Minh
 * @since 05/11/2025
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class SystemEventNotifyServiceImpl extends BaseServiceImpl<SystemEventNotify, Long, SystemEventNotifyRepository> implements SystemEventNotifyService {
    
    @Async
    @Override
    public void saveAsync(SystemEventNotify entity) {
        // Đã nằm trong transaction của saveAsync (@Transactional cấp class) - gọi repo thẳng, không self-invoke.
        repo.save(entity);
    }
    
    @Async
    @Override
    public void saveAllAsync(Iterable<SystemEventNotify> entities) {
        repo.saveAll(entities);
    }
}
