package com.fis.jobrunr.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.jobrunr.entity.ThreadGroup;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Repository cho ThreadGroup entity
 * 
 * @author FIS Team
 * @since 2025-10-07
 */
@Repository
public interface ThreadGroupRepository extends BaseRepository<ThreadGroup, UUID> {
    List<ThreadGroup> findAllByParentIdAndStatus(UUID parentId, int status);
    List<ThreadGroup> findAllByStatus(int status);

    ThreadGroup findFirstByCode(String code);
}
