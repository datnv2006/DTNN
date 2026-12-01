package com.fis.category.repository;

import com.fis.category.entity.DocTypeGridParam;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Repository
public interface DocTypeGridParamRepository extends BaseRepository<DocTypeGridParam, Long> {

    List<DocTypeGridParam> findByDocTypeGridIdOrderBySortOrderAsc(Long docTypeGridId);

    List<DocTypeGridParam> findByDocTypeGridIdInOrderByDocTypeGridIdAscSortOrderAsc(Collection<Long> docTypeGridIds);

    void deleteByDocTypeGridIdIn(Collection<Long> docTypeGridIds);
}
