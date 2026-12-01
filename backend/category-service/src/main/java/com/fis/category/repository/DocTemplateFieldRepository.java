package com.fis.category.repository;

import com.fis.category.entity.DocTemplateField;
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
public interface DocTemplateFieldRepository extends BaseRepository<DocTemplateField, Long> {

    List<DocTemplateField> findByDocTypeIdOrderBySortOrderAsc(Long docTypeId);

    void deleteByDocTypeId(Long docTypeId);

    @Query("select t.docTypeId, count(t) from DocTemplateField t where t.docTypeId in :docTypeIds group by t.docTypeId")
    List<Object[]> countGroupByDocTypeId(@Param("docTypeIds") Collection<Long> docTypeIds);
}
