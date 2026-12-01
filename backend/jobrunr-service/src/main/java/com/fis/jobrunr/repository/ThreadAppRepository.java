package com.fis.jobrunr.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.jobrunr.entity.ThreadApp;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Repository cho ThreadApp entity
 * 
 * @author FIS Team
 * @since 2025-10-07
 */
@Repository
public interface ThreadAppRepository extends BaseRepository<ThreadApp, UUID> {
    List<ThreadApp> findAllByStatus(int status);
    ThreadApp findFirstByCode(String code);
}
