package com.fis.category.repository;

import com.fis.category.entity.DocFieldRule;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Repository
public interface DocFieldRuleRepository extends BaseRepository<DocFieldRule, Long> {

    List<DocFieldRule> findByDocTypeFieldIdInOrderBySortOrderAsc(Collection<Long> docTypeFieldIds);

    void deleteByDocTypeFieldIdIn(Collection<Long> docTypeFieldIds);
}
