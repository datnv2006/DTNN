package com.fis.jobrunr.service.impl;

import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.jobrunr.base.ThreadState;
import com.fis.jobrunr.entity.ThreadManagement;
import com.fis.jobrunr.repository.ThreadManagementRepository;
import com.fis.jobrunr.service.ThreadManagementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Author: PhucVM
 * Date: 04/04/2023
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ThreadManagementServiceImpl extends BaseServiceImpl<ThreadManagement, String, ThreadManagementRepository> implements ThreadManagementService {
    
    private final ThreadManagementRepository threadManagementRepository;
    
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED, noRollbackFor = RuntimeException.class)
    public List<ThreadManagement> getAllActiveThread() {
        try {
            return threadManagementRepository.getAllActiveThread();
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
        }

        return new ArrayList<>();
    }

    @Override
    public List<ThreadManagement> findAllByGroupIdIn(List<UUID> ids) {
        return threadManagementRepository.findAllByGroupIdIn(ids);
    }
    
    @Override
    public Optional<ThreadManagement> findById(String id) {
        return threadManagementRepository.findById(id);
    }
    
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED, noRollbackFor = RuntimeException.class)
    public long countAll() {
        try {
            return threadManagementRepository.count();
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
        }
        
        return 0;
    }
    
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED, noRollbackFor = RuntimeException.class)
    public long countByStatus(ThreadState state) {
        try {
            return threadManagementRepository.countByStatus(state.value);
        } catch (Exception ex) {
            log.error(ex.getMessage(), ex);
        }
        
        return 0;
    }
    @Override
    public void deleteById(String id)
    {
        threadManagementRepository.deleteById(id);
    }
}
