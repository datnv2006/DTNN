package com.fis.category.repository;

import com.fis.category.entity.DocTypeFieldParam;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Repository
public interface DocTypeFieldParamRepository extends BaseRepository<DocTypeFieldParam, Long> {

    List<DocTypeFieldParam> findByDocTypeFieldIdOrderBySortOrderAsc(Long docTypeFieldId);

    List<DocTypeFieldParam> findByDocTypeFieldIdInOrderByDocTypeFieldIdAscSortOrderAsc(Collection<Long> docTypeFieldIds);

    void deleteByDocTypeFieldIdIn(Collection<Long> docTypeFieldIds);
}
