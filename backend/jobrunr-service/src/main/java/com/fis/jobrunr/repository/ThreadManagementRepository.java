package com.fis.jobrunr.repository;


import com.fis.data.repository.BaseRepository;
import com.fis.jobrunr.entity.ThreadManagement;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Author: PhucVM
 * Date: 04/04/2023
 */
@Repository
public interface ThreadManagementRepository extends BaseRepository<ThreadManagement, String> {

    @Query("SELECT a FROM ThreadManagement a WHERE a.groupId in :ids OR a.appId in :ids")
    List<ThreadManagement> findAllByGroupIdIn(List<UUID> ids);

    @Query("SELECT a FROM ThreadManagement a WHERE a.groupId = :id OR a.appId = :id")
    List<ThreadManagement> findAllByGroupId(UUID id);

    @Query("SELECT a FROM ThreadManagement a WHERE a.status = 1")
    List<ThreadManagement> getAllActiveThread();
    
    @Query("SELECT a FROM ThreadManagement a WHERE a.id like concat(:threadId,'%')")
    List<ThreadManagement> getAllLikeThreadId(@Param("threadId") String threadId);
    
    @Query("SELECT a FROM ThreadManagement a WHERE a.status = 1 AND upper(a.name) = upper(:name)")
    Optional<ThreadManagement> findByName(@Param("name") String name);
    
    long countByStatus(@Param("status") Integer status);
}
