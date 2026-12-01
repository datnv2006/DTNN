package com.fis.category.repository;

import com.fis.category.entity.WfDraft;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * @author system
 * @since 2026-08-20
 */
@Repository
public interface WfDraftRepository extends BaseRepository<WfDraft, Long> {

    Optional<WfDraft> findByProcessKey(String processKey);

    boolean existsByProcessKey(String processKey);
}
