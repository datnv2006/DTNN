package com.fis.category.repository;

import com.fis.category.entity.DocTypeLookupMap;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Repository
public interface DocTypeLookupMapRepository extends BaseRepository<DocTypeLookupMap, Long> {

    List<DocTypeLookupMap> findByDocTypeLookupIdOrderBySortOrderAsc(Long docTypeLookupId);

    List<DocTypeLookupMap> findByDocTypeLookupIdInOrderByDocTypeLookupIdAscSortOrderAsc(Collection<Long> docTypeLookupIds);

    void deleteByDocTypeLookupIdIn(Collection<Long> docTypeLookupIds);
}
