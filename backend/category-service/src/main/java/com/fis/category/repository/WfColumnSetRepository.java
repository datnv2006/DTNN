package com.fis.category.repository;

import com.fis.category.entity.WfColumnSet;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * @author system
 * @since 2026-08-21
 */
@Repository
public interface WfColumnSetRepository extends BaseRepository<WfColumnSet, Long> {

    Optional<WfColumnSet> findBySetCode(String setCode);

    boolean existsBySetCode(String setCode);
}
