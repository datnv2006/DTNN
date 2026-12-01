package com.fis.jobrunr.service;


import com.fis.data.service.BaseService;
import com.fis.jobrunr.base.ThreadState;
import com.fis.jobrunr.entity.ThreadManagement;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Author: PhucVM
 * Date: 04/04/2023
 */
public interface ThreadManagementService extends BaseService<ThreadManagement, String> {

    List<ThreadManagement> getAllActiveThread();
    
    List<ThreadManagement> findAllByGroupIdIn(List<UUID> ids);
    
    Optional<ThreadManagement> findById(String id);
    
    long countAll();
    
    long countByStatus(ThreadState state);
}
