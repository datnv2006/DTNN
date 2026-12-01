package com.fis.category.repository;

import com.fis.category.entity.DocTypeListCol;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Repository
public interface DocTypeListColRepository extends BaseRepository<DocTypeListCol, Long> {

    List<DocTypeListCol> findByDocTypeIdOrderBySortOrderAsc(Long docTypeId);

    void deleteByDocTypeId(Long docTypeId);

    @Query("select c.docTypeId, count(c) from DocTypeListCol c where c.docTypeId in :docTypeIds group by c.docTypeId")
    List<Object[]> countGroupByDocTypeId(@Param("docTypeIds") Collection<Long> docTypeIds);
}
